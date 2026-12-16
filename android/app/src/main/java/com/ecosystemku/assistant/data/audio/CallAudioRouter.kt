package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.coroutines.resume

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
 * Aturan murni penentuan jalur SCO Bluetooth berdasarkan mode mik TWS & fase giliran bicara.
 */
object CallAudioPolicyHelpers {
    fun shouldPreferBluetoothSco(
        twsMicMode: TwsMicMode,
        isListeningTurnActive: Boolean
    ): Boolean = when (twsMicMode) {
        TwsMicMode.PHONE_MIC -> false
        TwsMicMode.TWS_SCO_INSTANT -> true
        TwsMicMode.TWS_HYBRID -> isListeningTurnActive
    }
}

/**
 * Mengelola routing audio Mode Telepon Rem dengan prioritas:
 * TWS / Bluetooth -> Headset Kabel/USB -> Speaker (default bila tak ada perangkat eksternal) -> Earpiece.
 *
 * Mendukung mode:
 * - [TwsMicMode.PHONE_MIC]: A2DP (`MODE_NORMAL` + `USAGE_MEDIA`) untuk suara jernih, mic HP.
 * - [TwsMicMode.TWS_HYBRID]: SCO saat giliran mendengar (mic TWS), lalu balik ke A2DP saat Rem bicara.
 * - [TwsMicMode.TWS_SCO_INSTANT]: SCO (`MODE_IN_COMMUNICATION`) terus-menerus tanpa jeda transisi.
 */
class CallAudioRouter(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { runnable -> mainHandler.post(runnable) }

    private var savedMode: Int = AudioManager.MODE_NORMAL
    private var savedSpeakerphoneOn: Boolean = false
    private var isInCallMode: Boolean = false
    private var forceSpeaker: Boolean = false
    private var callbackRegistered: Boolean = false
    private var scoStarted: Boolean = false
    private var twsMicMode: TwsMicMode = TwsMicMode.PHONE_MIC
    private var isListeningTurnActive: Boolean = false

    private val _currentRoute = MutableStateFlow(CallAudioRoute.SPEAKER)
    val currentRoute: StateFlow<CallAudioRoute> = _currentRoute.asStateFlow()

    private val _requiresCommunicationUsage = MutableStateFlow(true)
    val requiresCommunicationUsage: StateFlow<Boolean> = _requiresCommunicationUsage.asStateFlow()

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

    fun setTwsMicMode(mode: TwsMicMode) {
        if (twsMicMode == mode) return
        twsMicMode = mode
        if (isInCallMode) {
            applyRoute()
        }
    }

    /**
     * Masuk ke Mode Telepon.
     *
     * Bila [preferSpeakerWhenNoExternal] bernilai `true` dan tidak ada TWS/headset tersambung,
     * output otomatis memakai Speaker perangkat; sebaliknya bila TWS/headset terdeteksi,
     * audio langsung diarahkan ke TWS/headset.
     */
    fun enterCallMode(preferSpeakerWhenNoExternal: Boolean = true): CallAudioRoute {
        if (!isInCallMode) {
            savedMode = runCatching { audioManager.mode }.getOrDefault(AudioManager.MODE_NORMAL)
            @Suppress("DEPRECATION")
            savedSpeakerphoneOn = runCatching { audioManager.isSpeakerphoneOn }.getOrDefault(false)
            isInCallMode = true
        }
        isListeningTurnActive = false
        registerDeviceCallbackIfNeeded()
        forceSpeaker = if (hasExternalOutputDevice()) false else preferSpeakerWhenNoExternal
        return applyRoute()
    }

    /**
     * Menyiapkan jalur mikrofon sebelum mulai merekam giliran bicara pengguna.
     * Pada mode [TwsMicMode.TWS_HYBRID] atau [TwsMicMode.TWS_SCO_INSTANT], menunggu
     * handshake Bluetooth SCO selesai sebelum `AudioRecord`/`SpeechRecognizer` berjalan.
     */
    suspend fun prepareMicTurnForBluetooth(): Boolean {
        isListeningTurnActive = true
        if (!isInCallMode || forceSpeaker) return true
        val wantSco = CallAudioPolicyHelpers.shouldPreferBluetoothSco(twsMicMode, isListeningTurnActive = true)
        if (!wantSco) {
            applyRoute()
            return true
        }
        val wasScoAlreadyActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val typeBefore = runCatching { audioManager.communicationDevice?.type }.getOrNull()
            typeBefore == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                typeBefore == AudioDeviceInfo.TYPE_BLE_HEADSET
        } else {
            @Suppress("DEPRECATION")
            runCatching { audioManager.isBluetoothScoOn }.getOrDefault(false)
        }
        applyRoute()
        if (!hasBluetoothScoDevice()) return true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val currentType = runCatching { audioManager.communicationDevice?.type }.getOrNull()
            val confirmed = if (currentType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                currentType == AudioDeviceInfo.TYPE_BLE_HEADSET
            ) {
                true
            } else {
                withTimeoutOrNull(1_400L) {
                    suspendCancellableCoroutine<Boolean> { cont ->
                        val listener = AudioManager.OnCommunicationDeviceChangedListener { dev ->
                            val t = dev?.type
                            if (t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                t == AudioDeviceInfo.TYPE_BLE_HEADSET
                            ) {
                                if (cont.isActive) cont.resume(true)
                            }
                        }
                        runCatching {
                            audioManager.addOnCommunicationDeviceChangedListener(mainExecutor, listener)
                        }.onFailure {
                            if (cont.isActive) cont.resume(false)
                            return@suspendCancellableCoroutine
                        }
                        cont.invokeOnCancellation {
                            runCatching { audioManager.removeOnCommunicationDeviceChangedListener(listener) }
                        }
                        val recheck = runCatching { audioManager.communicationDevice?.type }.getOrNull()
                        if (recheck == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            recheck == AudioDeviceInfo.TYPE_BLE_HEADSET
                        ) {
                            runCatching { audioManager.removeOnCommunicationDeviceChangedListener(listener) }
                            if (cont.isActive) cont.resume(true)
                        }
                    }
                } ?: false
            }
            if (confirmed && !wasScoAlreadyActive) {
                // TWS Bluetooth butuh waktu ~350-450ms setelah OS melaporkan SCO aktif
                // untuk memindahkan DSP internal dari A2DP ke HFP dan membuka mute speaker/mik.
                delay(SCO_AUDIO_SETTLE_MS)
            }
            return confirmed
        } else {
            if (!wasScoAlreadyActive) {
                delay(LEGACY_SCO_AUDIO_SETTLE_MS)
            }
            return true
        }
    }

    /**
     * Dipanggil saat Rem mulai bersuara TTS: pada mode [TwsMicMode.TWS_HYBRID], melepas SCO
     * agar TTS keluar jernih lewat A2DP.
     */
    fun onSpeakingTurnStarting() {
        isListeningTurnActive = false
        if (isInCallMode && twsMicMode == TwsMicMode.TWS_HYBRID) {
            applyRoute()
        }
    }

    fun getPreferredBluetoothInputDevice(): AudioDeviceInfo? {
        if (!isInCallMode || forceSpeaker) return null
        if (!CallAudioPolicyHelpers.shouldPreferBluetoothSco(twsMicMode, isListeningTurnActive)) {
            return null
        }
        val inputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).toList() }
            .getOrDefault(emptyList())
        return inputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }

    private fun hasBluetoothScoDevice(): Boolean {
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
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
            .getOrDefault(emptyList())
        return outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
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

    fun exitCallMode() {
        isInCallMode = false
        isListeningTurnActive = false
        forceSpeaker = false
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
        _requiresCommunicationUsage.value = false
        _currentRoute.value = CallAudioRoute.EARPIECE
    }

    private fun applyRoute(): CallAudioRoute {
        if (!isInCallMode) return _currentRoute.value

        if (forceSpeaker) {
            routeToSpeaker()
            return _currentRoute.value
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyRouteApi31()
        } else {
            applyRouteLegacy()
        }
        return _currentRoute.value
    }

    private fun routeToSpeaker() {
        stopLegacySco()
        val hasExternal = hasExternalOutputDevice()
        if (!hasExternal) {
            // Mode Telepon bersifat bergantian (mic mati saat Rem bicara), sehingga bila tidak ada
            // TWS/headset, memakai MODE_NORMAL + USAGE_MEDIA memberi volume speaker penuh tanpa
            // tercekik limiter/AEC stream panggilan Android.
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                }
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = AudioManager.MODE_NORMAL
            }
            _requiresCommunicationUsage.value = false
            _currentRoute.value = CallAudioRoute.SPEAKER
            return
        }

        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = audioManager.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                if (speaker != null) {
                    audioManager.setCommunicationDevice(speaker)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = true
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
            }
        }
        _requiresCommunicationUsage.value = true
        _currentRoute.value = CallAudioRoute.SPEAKER
    }

    private fun applyRouteApi31() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val commDevices = runCatching { audioManager.availableCommunicationDevices }.getOrDefault(emptyList())
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
            .getOrDefault(emptyList())

        val preferSco = CallAudioPolicyHelpers.shouldPreferBluetoothSco(twsMicMode, isListeningTurnActive)
        if (preferSco) {
            val btSco = commDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_HEARING_AID
            }
            if (btSco != null) {
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.setCommunicationDevice(btSco)
                }
                _requiresCommunicationUsage.value = true
                _currentRoute.value = CallAudioRoute.BLUETOOTH
                return
            }
        }

        // Mode Telepon bersifat bergantian (mic mati saat Rem bicara): gunakan MODE_NORMAL + USAGE_MEDIA
        // untuk TWS A2DP dan headset kabel agar tidak bentrok dengan lifecycle SCO/SpeechRecognizer.
        val hasBluetoothMedia = outputs.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        if (hasBluetoothMedia) {
            runCatching {
                audioManager.clearCommunicationDevice()
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = AudioManager.MODE_NORMAL
            }
            _requiresCommunicationUsage.value = false
            _currentRoute.value = CallAudioRoute.BLUETOOTH
            return
        }

        val hasWired = outputs.any { isWiredOutput(it) } ||
            commDevices.any {
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            }
        if (hasWired) {
            runCatching {
                audioManager.clearCommunicationDevice()
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = AudioManager.MODE_NORMAL
            }
            _requiresCommunicationUsage.value = false
            _currentRoute.value = CallAudioRoute.WIRED_HEADSET
            return
        }

        val btComm = commDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_HEARING_AID ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        if (btComm != null) {
            runCatching {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                audioManager.setCommunicationDevice(btComm)
            }
            _requiresCommunicationUsage.value = true
            _currentRoute.value = CallAudioRoute.BLUETOOTH
            return
        }

        val earpiece = commDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (earpiece != null) {
                audioManager.setCommunicationDevice(earpiece)
            } else {
                audioManager.clearCommunicationDevice()
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
        }
        _requiresCommunicationUsage.value = true
        _currentRoute.value = CallAudioRoute.EARPIECE
    }

    @Suppress("DEPRECATION")
    private fun applyRouteLegacy() {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
            .getOrDefault(emptyList())
        val hasSco = outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        val hasA2dp = outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        val hasWired = outputs.any { isWiredOutput(it) }

        val preferSco = CallAudioPolicyHelpers.shouldPreferBluetoothSco(twsMicMode, isListeningTurnActive)

        when {
            preferSco && hasSco -> {
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.isSpeakerphoneOn = false
                    if (!scoStarted) {
                        audioManager.startBluetoothSco()
                        scoStarted = true
                    }
                    audioManager.isBluetoothScoOn = true
                }
                _requiresCommunicationUsage.value = true
                _currentRoute.value = CallAudioRoute.BLUETOOTH
            }
            hasA2dp -> {
                stopLegacySco()
                runCatching {
                    audioManager.isSpeakerphoneOn = false
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
                _requiresCommunicationUsage.value = false
                _currentRoute.value = CallAudioRoute.BLUETOOTH
            }
            hasWired -> {
                stopLegacySco()
                runCatching {
                    audioManager.isSpeakerphoneOn = false
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
                _requiresCommunicationUsage.value = false
                _currentRoute.value = CallAudioRoute.WIRED_HEADSET
            }
            hasSco -> {
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.isSpeakerphoneOn = false
                    if (!scoStarted) {
                        audioManager.startBluetoothSco()
                        scoStarted = true
                    }
                    audioManager.isBluetoothScoOn = true
                }
                _requiresCommunicationUsage.value = true
                _currentRoute.value = CallAudioRoute.BLUETOOTH
            }
            else -> {
                stopLegacySco()
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.isSpeakerphoneOn = false
                }
                _requiresCommunicationUsage.value = true
                _currentRoute.value = CallAudioRoute.EARPIECE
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

    private fun isBluetoothOutput(device: AudioDeviceInfo): Boolean {
        return device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                device.type == AudioDeviceInfo.TYPE_HEARING_AID)
    }

    private fun isWiredOutput(device: AudioDeviceInfo): Boolean {
        return device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            device.type == AudioDeviceInfo.TYPE_USB_HEADSET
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

    private companion object {
        private const val SCO_AUDIO_SETTLE_MS = 380L
        private const val LEGACY_SCO_AUDIO_SETTLE_MS = 500L
    }
}
