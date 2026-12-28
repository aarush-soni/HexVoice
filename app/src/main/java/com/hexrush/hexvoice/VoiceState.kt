package com.hexrush.hexvoice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class PeerInfo(
    val id: String,
    val name: String,
    val volume: Float = 1f,
    val speaking: Boolean = false,
    val state: String = "connecting",
    val muted: Boolean = false,
    val localMuted: Boolean = false
)

// What the screen shows. Written by VoiceClient and VoiceService.
object VoiceState {
    var inRoom by mutableStateOf(false)
    var room by mutableStateOf("")
    var status by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var myMuted by mutableStateOf(false)
    var mySpeaking by mutableStateOf(false)
    var speaker by mutableStateOf(false)
    var ptt by mutableStateOf(false)
    var deafened by mutableStateOf(false)
    var sounds by mutableStateOf(true)
    var peers by mutableStateOf<List<PeerInfo>>(emptyList())

    fun reset() {
        inRoom = false
        status = ""
        myMuted = false
        mySpeaking = false
        ptt = false
        deafened = false
        peers = emptyList()
    }
}
