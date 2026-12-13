package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Rute output audio aktif saat Mode Telepon Rem berlangsung.
 */
enum class CallAudioRoute {
    BLUETOOTH,
    WIRED_HEADSET,
    SPEAKER,
    EARPIECE
}

/**
 * Pilihan perilaku mikrofon & codec Bluetooth saat Mode Telepon Rem berlangsung.
 */
enum class BluetoothCallAudioMode(
    val key: String,
    val label: String,
    val description: String
) {
    CLEAR_AUDIO_PHONE_MIC(
        key = "clear_phone_mic",
        label = "Suara Jernih (Mic HP)",
        description = "Suara Rem jernih via Bluetooth media (A2DP), menggunakan mikrofon HP (cocok bila HP dekat)."
    ),
    TWS_MIC_SCO(
        key = "tws_mic_sco",
        label = "Mic TWS Stabil (Jarak Jauh)",
        description = "Memakai mikrofon TWS (Bluetooth SCO/HFP) sepanjang panggilan, paling stabil untuk bicara jarak jauh."
    ),
    HYBRID_AUTO_SWITCH(
        key = "hybrid_auto_switch",
        label = "Gonta-Ganti Otomatis (Hybrid)",
        description = "Mic TWS (SCO) aktif saat mendengarkan, pindah ke suara jernih (A2DP) saat Rem bicara dengan nada bip penanda."
    );

    companion object {
        const val PREF_KEY = "asisten_bt_call_audio_mode"

        fun fromKey(raw: String?): BluetoothCallAudioMode {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.key.equals(clean, ignoreCase = true) }
                ?: CLEAR_AUDIO_PHONE_MIC
        }
    }
}

/**
 * Fase sesi panggilan untuk menentukan apakah Bluetooth perlu memakai jalur mikrofon (SCO)
 * atau jalur media jernih (A2DP) pada mode [BluetoothCallAudioMode.HYBRID_AUTO_SWITCH].
 */
enum class CallAudioPhase {
    LISTENING,
    SPEAKING
}

internal enum class CallTransportKind {
    NORMAL_MEDIA,
    BLUETOOTH_A2DP,
    BLUETOOTH_SCO,
    WIRED,
    SPEAKER_COMM,
    EARPIECE_COMM
}

internal data class CallAudioRoutingDecision(
    val route: CallAudioRoute,
    val useCommunicationMode: Boolean,
    val useSco: Boolean,
    val requiresCommunicationUsage: Boolean,
    val transportKind: CallTransportKind
)

internal object CallAudioRoutingLogic {
    fun decide(
        forceSpeaker: Boolean,
        bluetoothMode: BluetoothCallAudioMode,
        phase: CallAudioPhase,
        hasA2dp: Boolean,
        hasSco: Boolean,
        hasBleHeadset: Boolean,
        hasWired: Boolean
    ): CallAudioRoutingDecision {
        val hasAnyExternal = hasA2dp || hasSco || hasBleHeadset || hasWired
        if (forceSpeaker) {
            return if (!hasAnyExternal) {
                CallAudioRoutingDecision(
                    route = CallAudioRoute.SPEAKER,
                    useCommunicationMode = false,
                    useSco = false,
                    requiresCommunicationUsage = false,
                    transportKind = CallTransportKind.NORMAL_MEDIA
                )
            } else {
                CallAudioRoutingDecision(
                    route = CallAudioRoute.SPEAKER,
                    useCommunicationMode = true,
                    useSco = false,
                    requiresCommunicationUsage = true,
                    transportKind = CallTransportKind.SPEAKER_COMM
                )
            }
        }

        val hasBt = hasA2dp || hasSco || hasBleHeadset
        if (hasBt) {
            return when (bluetoothMode) {
                BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC -> {
                    if (hasA2dp || hasBleHeadset) {
                        CallAudioRoutingDecision(
                            route = CallAudioRoute.BLUETOOTH,
                            useCommunicationMode = false,
                            useSco = false,
                            requiresCommunicationUsage = false,
                            transportKind = CallTransportKind.BLUETOOTH_A2DP
                        )
                    } else {
                        CallAudioRoutingDecision(
                            route = CallAudioRoute.BLUETOOTH,
                            useCommunicationMode = true,
                            useSco = true,
                            requiresCommunicationUsage = true,
                            transportKind = CallTransportKind.BLUETOOTH_SCO
                        )
                    }
                }
                BluetoothCallAudioMode.TWS_MIC_SCO -> {
                    if (hasSco || hasBleHeadset) {
                        CallAudioRoutingDecision(
                            route = CallAudioRoute.BLUETOOTH,
                            useCommunicationMode = true,
                            useSco = hasSco,
                            requiresCommunicationUsage = true,
                            transportKind = CallTransportKind.BLUETOOTH_SCO
                        )
                    } else {
                        CallAudioRoutingDecision(
                            route = CallAudioRoute.BLUETOOTH,
                            useCommunicationMode = false,
                            useSco = false,
                            requiresCommunicationUsage = false,
                            transportKind = CallTransportKind.BLUETOOTH_A2DP
                        )
                    }
                }
                BluetoothCallAudioMode.HYBRID_AUTO_SWITCH -> {
                    if (phase == CallAudioPhase.LISTENING && (hasSco || hasBleHeadset)) {
                        CallAudioRoutingDecision(
                            route = CallAudioRoute.BLUETOOTH,
                            useCommunicationMode = true,
                            useSco = hasSco,
                            requiresCommunicationUsage = true,
                            transportKind = CallTransportKind.BLUETOOTH_SCO
                        )
                    } else if (hasA2dp || hasBleHeadset) {
                        CallAudioRoutingDecision(
                            route = CallAudioRoute.BLUETOOTH,
                            useCommunicationMode = false,
                            useSco = false,
                            requiresCommunicationUsage = false,
                            transportKind = CallTransportKind.BLUETOOTH_A2DP
                        )
                    } else {
                        CallAudioRoutingDecision(
                            route = CallAudioRoute.BLUETOOTH,
                            useCommunicationMode = true,
                            useSco = true,
                            requiresCommunicationUsage = true,
                            transportKind = CallTransportKind.BLUETOOTH_SCO
                        )
                    }
                }
            }
        }

        if (hasWired) {
            return CallAudioRoutingDecision(
                route = CallAudioRoute.WIRED_HEADSET,
                useCommunicationMode = false,
                useSco = false,
                requiresCommunicationUsage = false,
                transportKind = CallTransportKind.WIRED
            )
        }

        return CallAudioRoutingDecision(
            route = CallAudioRoute.EARPIECE,
            useCommunicationMode = true,
            useSco = false,
            requiresCommunicationUsage = true,
            transportKind = CallTransportKind.EARPIECE_COMM
        )
    }
}

/**
 * Mengelola routing audio Mode Telepon Rem dengan prioritas:
 * TWS / Bluetooth -> Headset Kabel/USB -> Speaker (default bila tak ada perangkat eksternal) -> Earpiece.
 *
 * Mendukung 3 mode Bluetooth ([BluetoothCallAudioMode]):
 * - [BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC]: `MODE_NORMAL` + A2DP (mic HP).
 * - [BluetoothCallAudioMode.TWS_MIC_SCO]: `MODE_IN_COMMUNICATION` + SCO aktif selama panggilan (mic TWS stabil).
 * - [BluetoothCallAudioMode.HYBRID_AUTO_SWITCH]: SCO aktif saat mendengarkan, pindah ke A2DP saat Rem bicara.
 *
 * Mendukung perangkat BLE Audio (`TYPE_BLE_HEADSET`), Bluetooth HFP/SCO (`TYPE_BLUETOOTH_SCO`),
 * maupun TWS A2DP-only (`TYPE_BLUETOOTH_A2DP`) tanpa mewajibkan izin runtime Bluetooth.
 */
class CallAudioRouter(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var savedMode: Int = AudioManager.MODE_NORMAL
    private var savedSpeakerphoneOn: Boolean = false
    private var isInCallMode: Boolean = false
    private var forceSpeaker: Boolean = false
    private var callbackRegistered: Boolean = false
    private var scoStarted: Boolean = false
    private var lastTransportKind: CallTransportKind? = null

    private val _currentRoute = MutableStateFlow(CallAudioRoute.SPEAKER)
    val currentRoute: StateFlow<CallAudioRoute> = _currentRoute.asStateFlow()

    private val _requiresCommunicationUsage = MutableStateFlow(true)
    val requiresCommunicationUsage: StateFlow<Boolean> = _requiresCommunicationUsage.asStateFlow()

    private val _bluetoothMode = MutableStateFlow(BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC)
    val bluetoothMode: StateFlow<BluetoothCallAudioMode> = _bluetoothMode.asStateFlow()

    private val _callPhase = MutableStateFlow(CallAudioPhase.LISTENING)
    val callPhase: StateFlow<CallAudioPhase> = _callPhase.asStateFlow()

    private val _isBluetoothScoActive = MutableStateFlow(false)
    val isBluetoothScoActive: StateFlow<Boolean> = _isBluetoothScoActive.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (!isInCallMode) return
            // Bila TWS atau headset baru tersambung di tengah panggilan, otomatis arahkan ke sana.
            if (addedDevices != null && addedDevices.any { isBluetoothOutput(it) || isWiredOutput(it) }) {
                forceSpeaker = false
            }
            applyRoute()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (!isInCallMode) return
            applyRoute()
        }
    }

    /**
     * Masuk ke Mode Telepon.
     *
     * Bila [preferSpeakerWhenNoExternal] bernilai `true` dan tidak ada TWS/headset tersambung,
     * output otomatis memakai Speaker perangkat; sebaliknya bila TWS/headset terdeteksi,
     * audio langsung diarahkan ke TWS/headset sesuai [bluetoothMode].
     */
    fun enterCallMode(
        preferSpeakerWhenNoExternal: Boolean = true,
        bluetoothMode: BluetoothCallAudioMode = _bluetoothMode.value,
        initialPhase: CallAudioPhase = CallAudioPhase.LISTENING
    ): CallAudioRoute {
        if (!isInCallMode) {
            savedMode = runCatching { audioManager.mode }.getOrDefault(AudioManager.MODE_NORMAL)
            @Suppress("DEPRECATION")
            savedSpeakerphoneOn = runCatching { audioManager.isSpeakerphoneOn }.getOrDefault(false)
            isInCallMode = true
        }
        _bluetoothMode.value = bluetoothMode
        _callPhase.value = initialPhase
        lastTransportKind = null
        registerDeviceCallbackIfNeeded()
        forceSpeaker = if (hasExternalOutputDevice()) false else preferSpeakerWhenNoExternal
        return applyRoute()
    }

    fun setBluetoothMode(mode: BluetoothCallAudioMode): CallAudioRoute {
        _bluetoothMode.value = mode
        if (!isInCallMode) return _currentRoute.value
        return applyRoute()
    }

    /**
     * Mengatur fase panggilan ([CallAudioPhase.LISTENING] / [CallAudioPhase.SPEAKING]).
     * Mengembalikan `true` apabila profil Bluetooth benar-benar berpindah antara SCO dan A2DP,
     * sehingga pemanggil dapat memberi jeda transisi ~450 ms sebelum merekam atau memutar audio.
     */
    fun setCallPhase(phase: CallAudioPhase): Boolean {
        val prevTransport = lastTransportKind
        _callPhase.value = phase
        if (!isInCallMode) return false
        applyRoute()
        val nextTransport = lastTransportKind
        return (prevTransport == CallTransportKind.BLUETOOTH_A2DP && nextTransport == CallTransportKind.BLUETOOTH_SCO) ||
            (prevTransport == CallTransportKind.BLUETOOTH_SCO && nextTransport == CallTransportKind.BLUETOOTH_A2DP)
    }

    /**
     * Toggle atau atur paksa Speaker perangkat.
     * Saat [enabled] == `false`, audio otomatis kembali ke TWS/headset (jika tersambung) atau Earpiece.
     */
    fun setSpeakerEnabled(enabled: Boolean): CallAudioRoute {
        if (!isInCallMode) return _currentRoute.value
        forceSpeaker = enabled
        return applyRoute()
    }

    /**
     * Toggle output audio secara pintar:
     * - Jika sedang di Speaker -> pindah ke TWS/Headset (jika ada) atau Earpiece.
     * - Jika sedang di TWS/Headset/Earpiece -> pindah ke Speaker.
     */
    fun toggleOutputRoute(): CallAudioRoute {
        if (!isInCallMode) return _currentRoute.value
        val nextForceSpeaker = _currentRoute.value != CallAudioRoute.SPEAKER
        return setSpeakerEnabled(nextForceSpeaker)
    }

    fun isBluetoothMicAvailable(): Boolean {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
            .getOrDefault(emptyList())
        if (outputs.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val comm = runCatching { audioManager.availableCommunicationDevices }.getOrDefault(emptyList())
            if (comm.any {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
            ) {
                return true
            }
        }
        return false
    }

    /**
     * Memutar nada singkat ("bip" saat mic siap atau nada sambung 2-ketuk saat call via gesture TWS).
     */
    suspend fun playCueTone(isConnectChime: Boolean = false) = withContext(Dispatchers.IO) {
        runCatching {
            val sampleRate = 16_000
            val pcm = buildCueTonePcm16(sampleRate = sampleRate, isConnectChime = isConnectChime)
            val minBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(pcm.size)
            val bufferSize = maxOf(pcm.size, minBytes)
            val padded = if (pcm.size < bufferSize) {
                ByteArray(bufferSize).also { pcm.copyInto(it) }
            } else {
                pcm
            }
            val usage = if (_requiresCommunicationUsage.value) {
                AudioAttributes.USAGE_VOICE_COMMUNICATION
            } else {
                AudioAttributes.USAGE_MEDIA
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(usage)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setSampleRate(sampleRate)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            try {
                track.write(padded, 0, padded.size)
                track.play()
                val durationMs = (pcm.size / 2L) * 1000L / sampleRate
                delay(durationMs + 30L)
            } finally {
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop()
                    }
                }
                runCatching { track.release() }
            }
        }
        Unit
    }

    fun exitCallMode() {
        isInCallMode = false
        forceSpeaker = false
        lastTransportKind = null
        unregisterDeviceCallback()
        stopLegacySco()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = savedSpeakerphoneOn
            audioManager.mode = savedMode
        }
        _isBluetoothScoActive.value = false
        _requiresCommunicationUsage.value = false
        _currentRoute.value = CallAudioRoute.EARPIECE
    }

    private fun applyRoute(): CallAudioRoute {
        if (!isInCallMode) return _currentRoute.value

        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
            .getOrDefault(emptyList())
        val commDevices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.availableCommunicationDevices }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val hasA2dp = outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        val hasSco = outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO } ||
            commDevices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        val hasBleHeadset = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
            outputs.any { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET } ||
                commDevices.any { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
            )
        val hasWired = outputs.any { isWiredOutput(it) } ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && commDevices.any {
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            })

        val decision = CallAudioRoutingLogic.decide(
            forceSpeaker = forceSpeaker,
            bluetoothMode = _bluetoothMode.value,
            phase = _callPhase.value,
            hasA2dp = hasA2dp,
            hasSco = hasSco,
            hasBleHeadset = hasBleHeadset,
            hasWired = hasWired
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyDecisionApi31(decision, commDevices)
        } else {
            applyDecisionLegacy(decision)
        }

        lastTransportKind = decision.transportKind
        _isBluetoothScoActive.value = decision.transportKind == CallTransportKind.BLUETOOTH_SCO
        _requiresCommunicationUsage.value = decision.requiresCommunicationUsage
        _currentRoute.value = decision.route
        return decision.route
    }

    private fun applyDecisionApi31(
        decision: CallAudioRoutingDecision,
        commDevices: List<AudioDeviceInfo>
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        when (decision.transportKind) {
            CallTransportKind.NORMAL_MEDIA,
            CallTransportKind.BLUETOOTH_A2DP,
            CallTransportKind.WIRED -> {
                stopLegacySco()
                runCatching {
                    audioManager.clearCommunicationDevice()
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = false
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
            }
            CallTransportKind.SPEAKER_COMM -> {
                stopLegacySco()
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    val speaker = commDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) {
                        audioManager.setCommunicationDevice(speaker)
                    } else {
                        @Suppress("DEPRECATION")
                        audioManager.isSpeakerphoneOn = true
                    }
                }
            }
            CallTransportKind.BLUETOOTH_SCO -> {
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = false
                    val btComm = commDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_HEARING_AID
                    }
                    if (btComm != null) {
                        audioManager.setCommunicationDevice(btComm)
                    } else {
                        @Suppress("DEPRECATION")
                        if (!scoStarted) {
                            audioManager.startBluetoothSco()
                            scoStarted = true
                        }
                        @Suppress("DEPRECATION")
                        audioManager.isBluetoothScoOn = true
                    }
                }
            }
            CallTransportKind.EARPIECE_COMM -> {
                stopLegacySco()
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    val earpiece = commDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                    if (earpiece != null) {
                        audioManager.setCommunicationDevice(earpiece)
                    } else {
                        audioManager.clearCommunicationDevice()
                        @Suppress("DEPRECATION")
                        audioManager.isSpeakerphoneOn = false
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun applyDecisionLegacy(decision: CallAudioRoutingDecision) {
        when (decision.transportKind) {
            CallTransportKind.NORMAL_MEDIA,
            CallTransportKind.BLUETOOTH_A2DP,
            CallTransportKind.WIRED -> {
                stopLegacySco()
                runCatching {
                    audioManager.isSpeakerphoneOn = false
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
            }
            CallTransportKind.SPEAKER_COMM -> {
                stopLegacySco()
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.isSpeakerphoneOn = true
                }
            }
            CallTransportKind.BLUETOOTH_SCO -> {
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.isSpeakerphoneOn = false
                    if (!scoStarted) {
                        audioManager.startBluetoothSco()
                        scoStarted = true
                    }
                    audioManager.isBluetoothScoOn = true
                }
            }
            CallTransportKind.EARPIECE_COMM -> {
                stopLegacySco()
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.isSpeakerphoneOn = false
                }
            }
        }
    }

    private fun hasExternalOutputDevice(): Boolean {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
            .getOrDefault(emptyList())
        if (outputs.any { isBluetoothOutput(it) || isWiredOutput(it) }) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val comm = runCatching { audioManager.availableCommunicationDevices }.getOrDefault(emptyList())
            if (comm.any { isBluetoothOutput(it) || isWiredOutput(it) }) return true
        }
        return false
    }

    @Suppress("DEPRECATION")
    private fun stopLegacySco() {
        if (!scoStarted) return
        scoStarted = false
        runCatching {
            audioManager.isBluetoothScoOn = false
            audioManager.stopBluetoothSco()
        }
    }

    private fun registerDeviceCallbackIfNeeded() {
        if (callbackRegistered) return
        callbackRegistered = true
        runCatching {
            audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        }
    }

    private fun unregisterDeviceCallback() {
        if (!callbackRegistered) return
        callbackRegistered = false
        runCatching {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
        }
    }

    companion object {
        const val HYBRID_TRANSITION_DELAY_MS = 450L

        fun isBluetoothAudioConnected(context: Context): Boolean {
            val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return false
            val outputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
                .getOrDefault(emptyList())
            if (outputs.any { isBluetoothOutput(it) }) return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val comm = runCatching { am.availableCommunicationDevices }.getOrDefault(emptyList())
                if (comm.any { isBluetoothOutput(it) }) return true
            }
            return false
        }

        internal fun isBluetoothOutput(device: AudioDeviceInfo): Boolean {
            return device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    device.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    device.type == AudioDeviceInfo.TYPE_HEARING_AID)
        }

        internal fun isWiredOutput(device: AudioDeviceInfo): Boolean {
            return device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                device.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }

        internal fun buildCueTonePcm16(sampleRate: Int = 16_000, isConnectChime: Boolean): ByteArray {
            val segments = if (isConnectChime) {
                listOf(
                    ToneSegment(freqHz = 784.0, durationMs = 55),
                    ToneSegment(freqHz = 0.0, durationMs = 20),
                    ToneSegment(freqHz = 1046.5, durationMs = 80)
                )
            } else {
                listOf(ToneSegment(freqHz = 880.0, durationMs = 75))
            }
            val totalSamples = segments.sumOf { (sampleRate * it.durationMs) / 1000 }
            val bytes = ByteArray(totalSamples * 2)
            var outIdx = 0
            val amplitude = 0.24 * 32767.0
            for (seg in segments) {
                val n = (sampleRate * seg.durationMs) / 1000
                val fadeSamples = minOf(n / 4, (sampleRate * 12) / 1000).coerceAtLeast(1)
                for (i in 0 until n) {
                    val sampleVal = if (seg.freqHz <= 0.0) {
                        0
                    } else {
                        val env = when {
                            i < fadeSamples -> 0.5 * (1.0 - cos(PI * i / fadeSamples))
                            i >= n - fadeSamples -> 0.5 * (1.0 - cos(PI * (n - 1 - i) / fadeSamples))
                            else -> 1.0
                        }
                        val wave = sin(2.0 * PI * seg.freqHz * i / sampleRate)
                        (wave * env * amplitude).toInt().coerceIn(-32768, 32767)
                    }
                    bytes[outIdx++] = (sampleVal and 0xFF).toByte()
                    bytes[outIdx++] = ((sampleVal ushr 8) and 0xFF).toByte()
                }
            }
            return bytes
        }

        private data class ToneSegment(val freqHz: Double, val durationMs: Int)
    }
}
