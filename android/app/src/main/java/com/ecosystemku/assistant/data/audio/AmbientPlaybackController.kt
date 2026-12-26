package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Controller singleton aplikasi untuk pemutaran Suara Alam.
 * - Menjaga satu instance `AmbientAudioEngine` & timer di level aplikasi sehingga tetap
 *   berjalan mulus saat layar mati, berpindah aplikasi, atau dipicu dari Assist Overlay.
 * - State UI chat, Setelan, Overlay, dan notifikasi Foreground Service selalu sinkron.
 */
class AmbientPlaybackController private constructor(
    private val appContext: Context
) {
    private val prefs = appContext.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
    private val engine = AmbientAudioEngine(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val customAmbientMutex = Mutex()

    private var timerJob: Job? = null
    private var persistJob: Job? = null
    private var isServiceActive = false
    private var isSpeaking = false
    private var isCallModeActive = false

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AmbientUiState> = _state.asStateFlow()

    private val _bannerEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val bannerEvents: SharedFlow<String> = _bannerEvents.asSharedFlow()

    private fun loadInitialState(): AmbientUiState {
        val persisted = AmbientStateCodec.decode(
            prefs.getString(AmbientPrefsKeys.PREF_AMBIENT_STATE_JSON, null)
        )
        val rawCustomFile = prefs.getString(AmbientPrefsKeys.PREF_AMBIENT_CUSTOM_FILE, null)
        val customFileExists = !rawCustomFile.isNullOrBlank() &&
            File(File(appContext.filesDir, AmbientPrefsKeys.CUSTOM_MUSIC_DIR), rawCustomFile).exists()
        val customFile = if (customFileExists) rawCustomFile else null
        val customLabel = if (customFile != null) {
            prefs.getString(AmbientPrefsKeys.PREF_AMBIENT_CUSTOM_LABEL, null)
        } else null
        val timerMins = persisted.lastTimerMinutes.coerceIn(0, AmbientPresets.MAX_TIMER_MINUTES)
        return AmbientUiState(
            isPlaying = false,
            volumes = persisted.volumes,
            customMixes = persisted.customMixes,
            timerMinutes = timerMins,
            remainingSeconds = if (timerMins > 0) timerMins * 60 else 0,
            customMusicFile = customFile,
            customMusicLabel = customLabel,
            activeLabel = inferLabel(persisted.volumes, persisted.customMixes)
        )
    }

    fun setSpeaking(speaking: Boolean) {
        if (isSpeaking == speaking) return
        isSpeaking = speaking
        syncPlayback(updateNotification = false)
    }

    fun setCallModeActive(active: Boolean) {
        if (isCallModeActive == active) return
        isCallModeActive = active
        syncPlayback(updateNotification = true)
    }

    fun togglePlaying() {
        val current = _state.value
        if (!current.isPlaying && !current.hasActiveVolume) {
            emitBanner("Geser salah satu slider atau pilih preset suara dulu")
            return
        }
        val nextPlaying = !current.isPlaying
        val nextRemaining = if (nextPlaying && current.timerMinutes > 0 && current.remainingSeconds <= 0) {
            current.timerMinutes * 60
        } else {
            current.remainingSeconds
        }
        _state.update {
            it.copy(
                isPlaying = nextPlaying,
                remainingSeconds = nextRemaining,
                activeLabel = it.activeLabel ?: inferLabel(it.volumes, it.customMixes)
            )
        }
        syncPlayback(updateNotification = true)
        syncTimer()
    }

    fun stopFromService() {
        val current = _state.value
        if (!current.isPlaying) return
        _state.update {
            it.copy(
                isPlaying = false,
                remainingSeconds = if (it.timerMinutes > 0) it.timerMinutes * 60 else 0
            )
        }
        isServiceActive = false
        engine.releaseAll()
        syncTimer()
    }

    fun stopPlayback(showBanner: Boolean = true): String {
        val wasActive = _state.value.isPlaying
        _state.update {
            it.copy(
                isPlaying = false,
                remainingSeconds = if (it.timerMinutes > 0) it.timerMinutes * 60 else 0
            )
        }
        syncPlayback(updateNotification = false)
        syncTimer()
        val msg = if (wasActive) "Suara alam dimatikan" else "Suara alam sudah mati"
        if (showBanner) emitBanner(msg)
        return msg
    }

    fun setChannelVolume(channelId: String, volume: Float) {
        if (channelId !in AmbientChannel.validIds) return
        val current = _state.value
        val clamped = if (volume.isFinite()) volume.coerceIn(0f, 1f) else 0f
        val nextVolumes = current.volumes.toMutableMap().apply {
            if (clamped <= 0.005f) remove(channelId) else put(channelId, clamped)
        }
        val hasAny = nextVolumes.values.any { it > 0.005f }
        val nextPlaying = when {
            !hasAny -> false
            clamped > 0.005f && !current.isPlaying -> true
            else -> current.isPlaying
        }
        val nextRemaining = if (nextPlaying && !current.isPlaying && current.timerMinutes > 0) {
            current.timerMinutes * 60
        } else if (!nextPlaying) {
            if (current.timerMinutes > 0) current.timerMinutes * 60 else 0
        } else {
            current.remainingSeconds
        }
        val updated = current.copy(
            isPlaying = nextPlaying,
            volumes = nextVolumes,
            remainingSeconds = nextRemaining,
            activeLabel = inferLabel(nextVolumes, current.customMixes)
        )
        _state.value = updated
        persistStateDebounced(updated)
        syncPlayback(updateNotification = true)
        syncTimer()
    }

    fun applyPreset(preset: AmbientMixPreset, durationMinutes: Int? = null) {
        val current = _state.value
        val cleanVolumes = AmbientStateCodec.sanitizeVolumes(preset.volumes)
        if (cleanVolumes.isEmpty()) return
        val nextTimer = durationMinutes?.coerceIn(0, AmbientPresets.MAX_TIMER_MINUTES) ?: current.timerMinutes
        val nextRemaining = if (nextTimer > 0) nextTimer * 60 else 0
        val updated = current.copy(
            isPlaying = true,
            volumes = cleanVolumes,
            timerMinutes = nextTimer,
            remainingSeconds = nextRemaining,
            activeLabel = preset.name
        )
        _state.value = updated
        persistState(updated)
        syncPlayback(updateNotification = true)
        syncTimer()
        val msg = if (nextTimer > 0) {
            "Mix \"${preset.name}\" aktif (${AmbientPlaybackHelper.formatDurationId(nextTimer)})"
        } else {
            "Mix \"${preset.name}\" aktif"
        }
        emitBanner(msg)
    }

    fun executeCommand(rawQuery: String, explicitDurationMinutes: Int? = null): String {
        val current = _state.value
        val (cleanQuery, inlineDuration) = AmbientPlaybackHelper.splitQueryAndDuration(rawQuery, null)
        val duration = explicitDurationMinutes?.coerceIn(0, AmbientPresets.MAX_TIMER_MINUTES) ?: inlineDuration

        // Khusus jika user hanya mengganti durasi saat sudah ada suara aktif
        if (cleanQuery.isBlank() && duration != null && current.hasActiveVolume) {
            val nextRemaining = if (duration > 0) duration * 60 else 0
            val updated = current.copy(
                isPlaying = true,
                timerMinutes = duration,
                remainingSeconds = nextRemaining,
                activeLabel = current.activeLabel ?: inferLabel(current.volumes, current.customMixes)
            )
            _state.value = updated
            persistState(updated)
            syncPlayback(updateNotification = true)
            syncTimer()
            val label = updated.activeLabel ?: "Suara Alam"
            val msg = "$label (${AmbientPlaybackHelper.formatDurationId(duration)})"
            emitBanner(msg)
            return msg
        }

        val plan = AmbientPlaybackHelper.resolveCommand(
            rawQuery = cleanQuery,
            customMixes = current.customMixes,
            currentVolumes = current.volumes
        )
        if (plan == null) {
            val msg = "Suara alam \"$rawQuery\" belum ditemukan"
            emitBanner(msg)
            return msg
        }

        // Jika slot custom_music diminta tapi belum ada file yang diimpor
        val finalVolumes = plan.volumes.toMutableMap()
        if (AmbientChannel.CUSTOM_MUSIC.id in finalVolumes && current.customMusicFile.isNullOrBlank()) {
            finalVolumes.remove(AmbientChannel.CUSTOM_MUSIC.id)
            if (finalVolumes.isEmpty()) {
                val msg = "Belum ada file musik ambient yang diimpor"
                emitBanner(msg)
                return msg
            }
        }

        val nextTimer = duration ?: current.timerMinutes
        val nextRemaining = when {
            duration != null -> if (duration > 0) duration * 60 else 0
            nextTimer > 0 && (!current.isPlaying || current.remainingSeconds <= 0) -> nextTimer * 60
            else -> current.remainingSeconds
        }
        val updated = current.copy(
            isPlaying = true,
            volumes = finalVolumes,
            timerMinutes = nextTimer,
            remainingSeconds = nextRemaining,
            activeLabel = plan.label
        )
        _state.value = updated
        persistState(updated)
        syncPlayback(updateNotification = true)
        syncTimer()
        val msg = if (nextTimer > 0) {
            "${plan.label} • ${AmbientPlaybackHelper.formatDurationId(nextTimer)}"
        } else {
            "${plan.label} aktif"
        }
        emitBanner(msg)
        return msg
    }

    fun saveCustomMix(name: String) {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) return
        val current = _state.value
        val cleanVolumes = AmbientStateCodec.sanitizeVolumes(current.volumes)
        if (cleanVolumes.isEmpty()) return
        val newMix = AmbientMixPreset(
            id = "mix_${System.currentTimeMillis()}",
            name = cleanName,
            volumes = cleanVolumes,
            isBuiltIn = false
        )
        val updated = current.copy(
            customMixes = current.customMixes + newMix,
            activeLabel = cleanName
        )
        _state.value = updated
        persistState(updated)
        emitBanner("Mix \"$cleanName\" disimpan")
    }

    fun deleteCustomMix(mixId: String) {
        val current = _state.value
        val nextMixes = current.customMixes.filterNot { it.id == mixId }
        if (nextMixes.size == current.customMixes.size) return
        val updated = current.copy(
            customMixes = nextMixes,
            activeLabel = inferLabel(current.volumes, nextMixes)
        )
        _state.value = updated
        persistState(updated)
    }

    fun setTimerMinutes(minutes: Int) {
        val cleanMinutes = minutes.coerceIn(0, AmbientPresets.MAX_TIMER_MINUTES)
        val updated = _state.value.copy(
            timerMinutes = cleanMinutes,
            remainingSeconds = if (cleanMinutes > 0) cleanMinutes * 60 else 0
        )
        _state.value = updated
        persistState(updated)
        syncPlayback(updateNotification = true)
        syncTimer()
    }

    fun resetVolumes() {
        val current = _state.value
        val updated = current.copy(
            isPlaying = false,
            volumes = emptyMap(),
            remainingSeconds = if (current.timerMinutes > 0) current.timerMinutes * 60 else 0,
            activeLabel = null
        )
        _state.value = updated
        persistState(updated)
        syncPlayback(updateNotification = false)
        syncTimer()
    }

    fun importCustomMusic(uri: Uri, resolveDisplayName: (Uri) -> String?) {
        scope.launch {
            val displayName = withContext(Dispatchers.IO) {
                resolveDisplayName(uri)?.trim()?.takeIf { it.isNotEmpty() } ?: "Musik Ambient"
            }
            var errorMessage: String? = null
            var updatedState: AmbientUiState? = null
            customAmbientMutex.withLock {
                val savedName = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = File(appContext.filesDir, AmbientPrefsKeys.CUSTOM_MUSIC_DIR).apply { mkdirs() }
                        val rawExt = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val ext = rawExt.takeIf { it in setOf("mp3", "ogg", "m4a", "wav", "aac", "flac", "opus") } ?: "mp3"
                        val outName = "custom_${System.currentTimeMillis()}.$ext"
                        val outFile = File(dir, outName)
                        val input = appContext.contentResolver.openInputStream(uri) ?: return@runCatching null
                        input.use { ins ->
                            FileOutputStream(outFile).use { outs ->
                                ins.copyTo(outs)
                            }
                        }
                        if (!AmbientAudioEngine.probeDecodableAudioFile(outFile)) {
                            outFile.delete()
                            errorMessage = "Format audio tidak bisa diputar"
                            return@runCatching null
                        }
                        dir.listFiles()?.forEach { old ->
                            if (old.isFile && old.name != outName) old.delete()
                        }
                        outName
                    }.getOrNull()
                }
                if (savedName == null) return@withLock
                prefs.edit()
                    .putString(AmbientPrefsKeys.PREF_AMBIENT_CUSTOM_FILE, savedName)
                    .putString(AmbientPrefsKeys.PREF_AMBIENT_CUSTOM_LABEL, displayName)
                    .apply()
                val current = _state.value
                val nextVolumes = current.volumes.toMutableMap()
                if ((nextVolumes[AmbientChannel.CUSTOM_MUSIC.id] ?: 0f) <= 0.005f) {
                    nextVolumes[AmbientChannel.CUSTOM_MUSIC.id] = 0.5f
                }
                val nextRemaining = if (current.timerMinutes > 0 && current.remainingSeconds <= 0) {
                    current.timerMinutes * 60
                } else {
                    current.remainingSeconds
                }
                val updated = current.copy(
                    volumes = nextVolumes,
                    customMusicFile = savedName,
                    customMusicLabel = displayName,
                    isPlaying = true,
                    remainingSeconds = nextRemaining,
                    activeLabel = inferLabel(nextVolumes, current.customMixes) ?: displayName
                )
                updatedState = updated
                _state.value = updated
                persistState(updated)
            }
            if (updatedState == null) {
                emitBanner(errorMessage ?: "Gagal memuat file audio ambient")
                return@launch
            }
            syncPlayback(updateNotification = true)
            syncTimer()
            emitBanner("Audio ambient \"$displayName\" siap diputar")
        }
    }

    fun clearCustomMusic() {
        scope.launch {
            customAmbientMutex.withLock {
                withContext(Dispatchers.IO) {
                    File(appContext.filesDir, AmbientPrefsKeys.CUSTOM_MUSIC_DIR).listFiles()?.forEach { it.delete() }
                }
                prefs.edit()
                    .remove(AmbientPrefsKeys.PREF_AMBIENT_CUSTOM_FILE)
                    .remove(AmbientPrefsKeys.PREF_AMBIENT_CUSTOM_LABEL)
                    .apply()
                val current = _state.value
                val nextVolumes = current.volumes.toMutableMap().apply {
                    remove(AmbientChannel.CUSTOM_MUSIC.id)
                }
                val hasAny = nextVolumes.values.any { it > 0.005f }
                val nextPlaying = current.isPlaying && hasAny
                val updated = current.copy(
                    volumes = nextVolumes,
                    customMusicFile = null,
                    customMusicLabel = null,
                    isPlaying = nextPlaying,
                    remainingSeconds = if (!nextPlaying && current.timerMinutes > 0) current.timerMinutes * 60 else current.remainingSeconds,
                    activeLabel = inferLabel(nextVolumes, current.customMixes)
                )
                _state.value = updated
                persistState(updated)
            }
            syncPlayback(updateNotification = true)
            syncTimer()
            emitBanner("Audio ambient kustom dihapus")
        }
    }

    private fun persistStateDebounced(state: AmbientUiState) {
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(250L)
            persistStateNow(state)
        }
    }

    private fun persistState(state: AmbientUiState) {
        persistJob?.cancel()
        persistJob = null
        persistStateNow(state)
    }

    private fun persistStateNow(state: AmbientUiState) {
        val persisted = AmbientPersistedState(
            volumes = state.volumes,
            customMixes = state.customMixes,
            lastTimerMinutes = state.timerMinutes
        )
        prefs.edit()
            .putString(AmbientPrefsKeys.PREF_AMBIENT_STATE_JSON, AmbientStateCodec.encode(persisted))
            .apply()
    }

    private fun syncPlayback(updateNotification: Boolean) {
        val ambient = _state.value
        val keepAlive = ambient.isPlaying && ambient.hasActiveVolume
        val audible = keepAlive && !isCallModeActive

        if (!keepAlive) {
            engine.releaseAll()
            if (isServiceActive) {
                isServiceActive = false
                AmbientPlaybackService.stop(appContext)
            }
            com.ecosystemku.assistant.widgets.RemWidgetUpdater.refreshAmbient(appContext)
            return
        }

        if (!isServiceActive) {
            isServiceActive = true
            AmbientPlaybackService.start(appContext)
        } else if (updateNotification) {
            AmbientPlaybackService.updateNotification(appContext, ambient)
        }
        if (updateNotification) {
            com.ecosystemku.assistant.widgets.RemWidgetUpdater.refreshAmbient(appContext)
        }

        if (!audible) {
            engine.releaseAll()
            return
        }

        val gain = AmbientFadeHelper.effectiveGain(
            timerEnabled = ambient.timerMinutes > 0,
            remainingSeconds = ambient.remainingSeconds,
            isCallModeActive = isCallModeActive,
            isSpeaking = isSpeaking
        )
        val customFile = ambient.customMusicFile
            ?.takeIf { it.isNotBlank() }
            ?.let { File(File(appContext.filesDir, AmbientPrefsKeys.CUSTOM_MUSIC_DIR), it) }
        engine.updateState(
            active = true,
            volumes = ambient.volumes,
            customMusicFile = customFile,
            gainMultiplier = gain
        )
    }

    private fun syncTimer() {
        val ambient = _state.value
        val shouldTick = ambient.isPlaying && ambient.timerMinutes > 0 && ambient.remainingSeconds > 0
        if (!shouldTick) {
            timerJob?.cancel()
            timerJob = null
            return
        }
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (true) {
                delay(1_000L)
                val curr = _state.value
                if (!curr.isPlaying || curr.timerMinutes <= 0) break
                val nextSec = (curr.remainingSeconds - 1).coerceAtLeast(0)
                if (nextSec <= 0) {
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            remainingSeconds = 0
                        )
                    }
                    syncPlayback(updateNotification = false)
                    emitBanner("Timer suara alam selesai")
                    break
                } else {
                    val updated = curr.copy(remainingSeconds = nextSec)
                    _state.value = updated
                    val inFade = nextSec <= AmbientFadeHelper.FADE_OUT_SECONDS
                    if (inFade) {
                        syncPlayback(updateNotification = true)
                    } else if (isServiceActive && (nextSec % 10 == 0 || nextSec == 60 || nextSec == 30)) {
                        AmbientPlaybackService.updateNotification(appContext, updated)
                    }
                }
            }
            timerJob = null
        }
    }

    private fun inferLabel(volumes: Map<String, Float>, customMixes: List<AmbientMixPreset>): String? {
        val clean = AmbientStateCodec.sanitizeVolumes(volumes)
        if (clean.isEmpty()) return null
        (AmbientPresets.BUILT_IN + customMixes).firstOrNull {
            AmbientStateCodec.sanitizeVolumes(it.volumes) == clean
        }?.let { return it.name }
        val names = clean.keys.mapNotNull { AmbientChannel.fromId(it)?.label }
        return when {
            names.isEmpty() -> null
            names.size == 1 -> names.first()
            names.size == 2 -> "${names[0]} + ${names[1]}"
            else -> "${names[0]} + ${names[1]} +${names.size - 2}"
        }
    }

    private fun emitBanner(msg: String) {
        _bannerEvents.tryEmit(msg)
    }

    companion object {
        @Volatile
        private var instance: AmbientPlaybackController? = null

        fun getInstance(context: Context): AmbientPlaybackController {
            return instance ?: synchronized(this) {
                instance ?: AmbientPlaybackController(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
