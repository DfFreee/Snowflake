package com.rcmiku.music.playback

import android.media.AudioDeviceInfo

/**
 * Pure guard deciding whether playback should immediately pause when audio output devices
 * are removed (Bluetooth A2DP/SCO/LE Audio, wired headset/headphones, USB headset/device),
 * preventing accidental loudspeaker blast while avoiding false pauses when another headset
 * remains connected.
 */
object AudioOutputDisconnectGuard {
    val PERSONAL_AUDIO_DEVICE_TYPES: Set<Int> = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE
    )

    fun shouldPauseOnDevicesRemoved(
        removedTypes: Set<Int>,
        remainingOutputTypes: Set<Int>,
        isPlaying: Boolean
    ): Boolean {
        if (!isPlaying) return false
        val removedPersonal = removedTypes.any { it in PERSONAL_AUDIO_DEVICE_TYPES }
        if (!removedPersonal) return false
        val stillHasPersonalOutput = remainingOutputTypes.any { it in PERSONAL_AUDIO_DEVICE_TYPES }
        return !stillHasPersonalOutput
    }
}
