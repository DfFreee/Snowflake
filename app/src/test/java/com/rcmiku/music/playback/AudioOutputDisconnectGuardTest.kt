package com.rcmiku.music.playback

import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioOutputDisconnectGuardTest {

    @Test
    fun pausesWhenBluetoothOrWiredOrBleOrUsbHeadsetDisconnectedWhilePlaying() {
        val personalDevices = listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE
        )
        for (deviceType in personalDevices) {
            assertTrue(
                "Expected pause for device type=$deviceType",
                AudioOutputDisconnectGuard.shouldPauseOnDevicesRemoved(
                    removedTypes = setOf(deviceType),
                    remainingOutputTypes = setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                    isPlaying = true
                )
            )
        }
    }

    @Test
    fun doesNotPauseWhenAnotherPersonalHeadsetRemainsConnected() {
        assertFalse(
            AudioOutputDisconnectGuard.shouldPauseOnDevicesRemoved(
                removedTypes = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP),
                remainingOutputTypes = setOf(
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                ),
                isPlaying = true
            )
        )
        assertFalse(
            AudioOutputDisconnectGuard.shouldPauseOnDevicesRemoved(
                removedTypes = setOf(AudioDeviceInfo.TYPE_USB_HEADSET),
                remainingOutputTypes = setOf(AudioDeviceInfo.TYPE_BLE_HEADSET),
                isPlaying = true
            )
        )
    }

    @Test
    fun doesNotPauseWhenNotPlayingOrNonPersonalDeviceRemoved() {
        assertFalse(
            AudioOutputDisconnectGuard.shouldPauseOnDevicesRemoved(
                removedTypes = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP),
                remainingOutputTypes = setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                isPlaying = false
            )
        )
        assertFalse(
            AudioOutputDisconnectGuard.shouldPauseOnDevicesRemoved(
                removedTypes = setOf(AudioDeviceInfo.TYPE_HDMI),
                remainingOutputTypes = setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                isPlaying = true
            )
        )
    }
}
