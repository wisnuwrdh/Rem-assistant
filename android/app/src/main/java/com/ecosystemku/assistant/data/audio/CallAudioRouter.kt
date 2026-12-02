package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
 * Mengelola routing audio Mode Telepon Rem dengan prioritas:
 * TWS / Bluetooth -> Headset Kabel/USB -> Speaker (default bila tak ada perangkat eksternal) -> Earpiece.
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
        registerDeviceCallbackIfNeeded()
        forceSpeaker = if (hasExternalOutputDevice()) false else preferSpeakerWhenNoExternal
        return applyRoute()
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

        val btComm = commDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_HEARING_AID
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

        val wiredComm = commDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        if (wiredComm != null) {
            runCatching {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                audioManager.setCommunicationDevice(wiredComm)
            }
            _requiresCommunicationUsage.value = true
            _currentRoute.value = CallAudioRoute.WIRED_HEADSET
            return
        }

        // TWS dalam mode A2DP-only (profil Calls dimatikan / belum negosiasi SCO) atau headphone 3.5mm tanpa mic:
        // Android tidak merutekan VOICE_COMMUNICATION ke A2DP, jadi gunakan MODE_NORMAL + USAGE_MEDIA.
        val hasA2dpOnly = outputs.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
        if (hasA2dpOnly) {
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

        val hasWiredNoMic = outputs.any { isWiredOutput(it) }
        if (hasWiredNoMic) {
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

        when {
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
            hasWired -> {
                stopLegacySco()
                runCatching {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.isSpeakerphoneOn = false
                }
                _requiresCommunicationUsage.value = true
                _currentRoute.value = CallAudioRoute.WIRED_HEADSET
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
}
