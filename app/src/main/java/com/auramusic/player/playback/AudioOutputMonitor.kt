package com.auramusic.player.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioOutputDevice(
    val name: String = "Altavoz interno",
    val category: String = "Altavoz",
    val isWireless: Boolean = false,
    val isUsbDac: Boolean = false,
    val isWiredHeadset: Boolean = false
) {
    val deviceKey: String
        get() = when {
            isUsbDac -> "USB:${name.trim().lowercase()}"
            isWiredHeadset -> "WIRED"
            isWireless -> "BT:${name.trim().lowercase()}"
            else -> "SPEAKER"
        }

    val isExternalHeadsetOrDevice: Boolean
        get() = isUsbDac || isWiredHeadset || isWireless
}

class AudioOutputMonitor(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _outputDevice = MutableStateFlow(detectActiveOutput())
    val outputDevice: StateFlow<AudioOutputDevice> = _outputDevice.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            _outputDevice.value = detectActiveOutput()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            _outputDevice.value = detectActiveOutput()
        }
    }

    init {
        runCatching { audioManager.registerAudioDeviceCallback(callback, null) }
    }

    fun refresh() {
        _outputDevice.value = detectActiveOutput()
    }

    fun release() {
        runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
    }

    private fun detectActiveOutput(): AudioOutputDevice {
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }.getOrDefault(emptyList())

        // Priority order: USB DAC -> Wired Headphones -> Bluetooth A2DP/BLE -> Built-in Speaker
        val usb = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (usb != null) {
            val label = usb.productName?.toString()?.trim().orEmpty().ifEmpty { "USB-C DAC" }
            return AudioOutputDevice(name = label, category = "USB-C Audio", isUsbDac = true)
        }

        val wired = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        if (wired != null) {
            return AudioOutputDevice(name = "Auriculares con cable", category = "Cable", isWiredHeadset = true)
        }

        val bt = outputs.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        if (bt != null) {
            val label = bt.productName?.toString()?.trim().orEmpty().ifEmpty { "Audio Bluetooth" }
            return AudioOutputDevice(name = label, category = "Bluetooth", isWireless = true)
        }

        return AudioOutputDevice(name = "Altavoz del teléfono", category = "Altavoz")
    }
}
