package com.hexrush.hexvoice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

// Puts the phone into "call" audio mode while you are in a room.
object VoiceAudio {
    private var savedMode = AudioManager.MODE_NORMAL
    private var savedSpeaker = false

    private fun am(c: Context) =
        c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun hasHeadset(c: Context): Boolean {
        val types = mutableSetOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        )
        if (Build.VERSION.SDK_INT >= 31) types.add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        return am(c).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any { it.type in types }
    }

    fun enter(c: Context) {
        val a = am(c)
        savedMode = a.mode
        @Suppress("DEPRECATION")
        savedSpeaker = a.isSpeakerphoneOn
        a.mode = AudioManager.MODE_IN_COMMUNICATION
        setSpeaker(c, !hasHeadset(c))
    }

    fun setSpeaker(c: Context, on: Boolean) {
        @Suppress("DEPRECATION")
        am(c).isSpeakerphoneOn = on
        VoiceState.speaker = on
    }

    fun exit(c: Context) {
        val a = am(c)
        @Suppress("DEPRECATION")
        a.isSpeakerphoneOn = savedSpeaker
        a.mode = savedMode
    }
}
