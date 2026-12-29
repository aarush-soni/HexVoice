package com.hexrush.hexvoice

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RTCStatsCollectorCallback
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// Talks to the HexVoice server to find the other people in the room, and
// sends voice to each of them directly (WebRTC). Everything here runs on one
// worker thread (exec) so the data never needs locks.
class VoiceClient(private val app: Context) {

    private open class SimpleSdp : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(e: String?) {}
        override fun onSetFailure(e: String?) {}
    }

    private class Peer(val id: String, var name: String) {
        var pc: PeerConnection? = null
        var remote: AudioTrack? = null
        var volume = 1.0
        var remoteSet = false
        val pendingIce = ArrayList<IceCandidate>()
        var level = 0.0
        var state = "connecting"
        var muted = false
        var localMute = false
        var color = 0
    }

    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadScheduledExecutor()
    private val http = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var factory: PeerConnectionFactory? = null
    private var source: AudioSource? = null
    private var local: AudioTrack? = null
    private var ws: WebSocket? = null
    private var ice: List<PeerConnection.IceServer> = emptyList()
    private val peers = HashMap<String, Peer>()
    private var myId = ""
    private var room = ""
    private var name = ""
    private var attempt = 0
    private var myLevel = 0.0
    private var deaf = false

    @Volatile
    private var closed = false

    // All work goes through here. After the room is left the worker thread is
    // shut down, and late callbacks from WebRTC or the socket must be ignored,
    // not crash the app. Errors inside a task are also contained.
    private fun post(block: () -> Unit) {
        if (exec.isShutdown) return
        try {
            exec.execute {
                try {
                    block()
                } catch (e: Throwable) {
                }
            }
        } catch (e: Throwable) {
        }
    }

    private fun later(delayMs: Long, block: () -> Unit) {
        if (exec.isShutdown) return
        try {
            exec.schedule({
                try {
                    block()
                } catch (e: Throwable) {
                }
            }, delayMs, TimeUnit.MILLISECONDS)
        } catch (e: Throwable) {
        }
    }

    // ---------- public ----------

    fun start(room: String, name: String) {
        this.room = room
        this.name = name
        post {
            try {
                createMedia()
                connect()
                try {
                    exec.scheduleWithFixedDelay({
                        try {
                            pollLevels()
                        } catch (e: Throwable) {
                        }
                    }, 1, 1, TimeUnit.SECONDS)
                } catch (e: Throwable) {
                }
            } catch (e: Throwable) {
                fail("Could not start voice: ${e.message}")
            }
        }
    }

    fun sendChat(text: String) {
        post { send(JSONObject().put("t", "chat").put("text", text.take(300))) }
    }

    fun setMuted(muted: Boolean) {
        post {
            local?.setEnabled(!muted)
            send(JSONObject().put("t", "mute").put("muted", muted))
            main.post { VoiceState.myMuted = muted }
        }
    }

    fun setVolume(id: String, v: Float) {
        post {
            val p = peers[id] ?: return@post
            p.volume = v.toDouble()
            applyVolume(p)
            publish()
        }
    }

    private fun applyVolume(p: Peer) {
        p.remote?.setVolume(if (deaf || p.localMute) 0.0 else p.volume)
    }

    // Silence one person for you only.
    fun setLocalMute(id: String, mute: Boolean) {
        post {
            val p = peers[id] ?: return@post
            p.localMute = mute
            applyVolume(p)
            publish()
        }
    }

    // Stop hearing everyone (they can still hear you).
    fun setDeafen(on: Boolean) {
        post {
            deaf = on
            for (p in peers.values) applyVolume(p)
            main.post { VoiceState.deafened = on }
        }
    }

    // A short beep when someone joins or leaves.
    private fun cue(joined: Boolean) {
        main.post {
            if (!VoiceState.sounds) return@post
            try {
                val tg = android.media.ToneGenerator(
                    android.media.AudioManager.STREAM_VOICE_CALL, 70
                )
                tg.startTone(
                    if (joined) android.media.ToneGenerator.TONE_PROP_ACK
                    else android.media.ToneGenerator.TONE_PROP_NACK,
                    160
                )
                main.postDelayed({ try { tg.release() } catch (e: Throwable) {} }, 500)
            } catch (e: Throwable) {
            }
        }
    }

    fun stop() {
        closed = true
        post {
            try {
                ws?.close(1000, "bye")
            } catch (e: Exception) {
            }
            closePeers()
            try {
                local?.dispose()
                source?.dispose()
                factory?.dispose()
            } catch (e: Throwable) {
            }
            local = null
            source = null
            factory = null
        }
        exec.shutdown()
    }

    // ---------- setup ----------

    private fun createMedia() {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(app)
                .createInitializationOptions()
        )
        val adm = JavaAudioDeviceModule.builder(app)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .createPeerConnectionFactory()
        adm.release()
        source = factory!!.createAudioSource(MediaConstraints())
        local = factory!!.createAudioTrack("hexvoice-mic", source)
        val startMuted = VoiceState.joinMuted || VoiceState.pttDefault
        local!!.setEnabled(!(startMuted || VoiceState.myMuted))
        if (startMuted) {
            main.post {
                VoiceState.myMuted = true
                if (VoiceState.pttDefault) VoiceState.ptt = true
            }
        }
    }

    private fun fetchIce(): List<PeerConnection.IceServer> {
        val out = ArrayList<PeerConnection.IceServer>()
        try {
            val req = Request.Builder().url("https://${ServerConfig.BASE}/ice").build()
            http.newCall(req).execute().use { r ->
                val arr: JSONArray = JSONObject(r.body!!.string()).getJSONArray("iceServers")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val urls = ArrayList<String>()
                    val u = o.get("urls")
                    if (u is JSONArray) {
                        for (k in 0 until u.length()) urls.add(u.getString(k))
                    } else urls.add(u.toString())
                    val b = PeerConnection.IceServer.builder(urls)
                    if (o.has("username")) b.setUsername(o.getString("username"))
                    if (o.has("credential")) b.setPassword(o.getString("credential"))
                    out.add(b.createIceServer())
                }
            }
        } catch (e: Exception) {
        }
        if (out.isEmpty()) {
            out.add(
                PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478")
                    .createIceServer()
            )
        }
        return out
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun connect() {
        if (closed) return
        setStatus(if (attempt == 0) "Connecting..." else "Reconnecting...")
        ice = fetchIce()
        val url = "wss://${ServerConfig.BASE}/ws?room=${enc(room)}&name=${enc(name)}&color=${VoiceState.myColor}"
        var sock: WebSocket? = null
        sock = http.newWebSocket(
            Request.Builder().url(url).build(),
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    post { if (webSocket === ws) handle(text) }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    post { if (webSocket === ws) lost(code, reason) }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, r: Response?) {
                    post {
                        if (webSocket === ws) lost(r?.code ?: 0, t.message ?: "")
                    }
                }
            }
        )
        ws = sock
    }

    private fun lost(code: Int, reason: String) {
        if (closed) return
        if (code == 403) {
            fail("This room is full.")
            return
        }
        if (code == 400) {
            fail("That room code is not valid.")
            return
        }
        closePeers()
        attempt++
        if (attempt > 8) {
            fail("Lost connection to the server.")
            return
        }
        setStatus("Reconnecting...")
        later(minOf(2000L * attempt, 10000L)) { connect() }
    }

    private fun fail(msg: String) {
        main.post {
            VoiceState.error = msg
            VoiceState.status = msg
        }
        closed = true
        main.post { VoiceService.requestLeave(app) }
    }

    // ---------- signalling ----------

    private fun send(o: JSONObject) {
        try {
            ws?.send(o.toString())
        } catch (e: Exception) {
        }
    }

    private fun handle(text: String) {
        val m = try {
            JSONObject(text)
        } catch (e: Exception) {
            return
        }
        when (m.optString("t")) {
            "welcome" -> {
                myId = m.getString("id")
                attempt = 0
                val arr = m.getJSONArray("peers")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.getString("id")
                    if (id == myId) continue
                    val p = addPeer(id, o.optString("name", "Player"), o.optInt("color", 0))
                    makeOffer(p)
                }
                setStatus("Connected")
                if (VoiceState.myMuted) send(JSONObject().put("t", "mute").put("muted", true))
                publish()
            }
            "join" -> {
                addPeer(m.getString("id"), m.optString("name", "Player"), m.optInt("color", 0))
                cue(true)
                publish()
            }
            "leave" -> {
                val known = peers.containsKey(m.getString("id"))
                removePeer(m.getString("id"))
                if (known) cue(false)
                publish()
            }
            "mute" -> {
                peers[m.getString("id")]?.muted = m.optBoolean("muted")
                publish()
            }
            "chat" -> {
                val mine = m.optString("from") == myId
                val msg = ChatMsg(
                    System.nanoTime(), m.optString("from"),
                    m.optString("name", "Player"), m.optInt("color", 0),
                    m.optString("text"), m.optLong("ts", System.currentTimeMillis()), mine
                )
                main.post {
                    VoiceState.chat = (VoiceState.chat + msg).takeLast(200)
                    if (!mine && !VoiceState.chatOpen) VoiceState.unread += 1
                }
            }
            "signal" -> onSignal(m.getString("from"), m.getJSONObject("data"))
        }
    }

    private fun sendSignal(to: String, data: JSONObject) {
        send(JSONObject().put("t", "signal").put("to", to).put("data", data))
    }

    private fun addPeer(id: String, name: String, color: Int = 0): Peer {
        peers[id]?.let { return it }
        val p = Peer(id, name)
        p.color = color
        val cfg = PeerConnection.RTCConfiguration(ice).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy =
                PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = factory!!.createPeerConnection(cfg, object : PeerConnection.Observer {
            override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
            override fun onAddStream(s: org.webrtc.MediaStream?) {}
            override fun onRemoveStream(s: org.webrtc.MediaStream?) {}
            override fun onDataChannel(d: org.webrtc.DataChannel?) {}
            override fun onRenegotiationNeeded() {}

            override fun onIceCandidate(c: IceCandidate) {
                val cand = JSONObject()
                    .put("sdpMid", c.sdpMid)
                    .put("sdpMLineIndex", c.sdpMLineIndex)
                    .put("candidate", c.sdp)
                post { sendSignal(id, JSONObject().put("candidate", cand)) }
            }

            override fun onAddTrack(r: RtpReceiver?, s: Array<out org.webrtc.MediaStream>?) {
                val t = r?.track()
                if (t is AudioTrack) {
                    post {
                        p.remote = t
                        t.setEnabled(true)
                        applyVolume(p)
                    }
                }
            }

            override fun onConnectionChange(s: PeerConnection.PeerConnectionState?) {
                post {
                    p.state = when (s) {
                        PeerConnection.PeerConnectionState.CONNECTED -> "connected"
                        PeerConnection.PeerConnectionState.FAILED -> "failed"
                        PeerConnection.PeerConnectionState.DISCONNECTED -> "reconnecting"
                        else -> "connecting"
                    }
                    publish()
                }
            }
        })
        p.pc = pc
        pc?.addTrack(local, listOf("hexvoice"))
        peers[id] = p
        return p
    }

    private fun removePeer(id: String) {
        val p = peers.remove(id) ?: return
        try {
            p.pc?.close()
            p.pc?.dispose()
        } catch (e: Throwable) {
        }
    }

    private fun closePeers() {
        for (id in peers.keys.toList()) removePeer(id)
        publish()
    }

    private fun makeOffer(p: Peer) {
        val pc = p.pc ?: return
        pc.createOffer(object : SimpleSdp() {
            override fun onCreateSuccess(d: SessionDescription) {
                pc.setLocalDescription(SimpleSdp(), d)
                post {
                    sendSignal(p.id, JSONObject().put("type", "offer").put("sdp", d.description))
                }
            }
        }, MediaConstraints())
    }

    private fun makeAnswer(p: Peer) {
        val pc = p.pc ?: return
        pc.createAnswer(object : SimpleSdp() {
            override fun onCreateSuccess(d: SessionDescription) {
                pc.setLocalDescription(SimpleSdp(), d)
                post {
                    sendSignal(p.id, JSONObject().put("type", "answer").put("sdp", d.description))
                }
            }
        }, MediaConstraints())
    }

    private fun onSignal(from: String, data: JSONObject) {
        val p = peers[from] ?: addPeer(from, "Player")
        val pc = p.pc ?: return
        if (data.has("type")) {
            val type = data.getString("type")
            val sd = SessionDescription(
                if (type == "offer") SessionDescription.Type.OFFER
                else SessionDescription.Type.ANSWER,
                data.getString("sdp")
            )
            pc.setRemoteDescription(object : SimpleSdp() {
                override fun onSetSuccess() {
                    post {
                        p.remoteSet = true
                        for (c in p.pendingIce) pc.addIceCandidate(c)
                        p.pendingIce.clear()
                        if (type == "offer") makeAnswer(p)
                    }
                }
            }, sd)
        } else if (data.has("candidate")) {
            val c = data.getJSONObject("candidate")
            val ic = IceCandidate(
                c.optString("sdpMid", "0"),
                c.optInt("sdpMLineIndex", 0),
                c.getString("candidate")
            )
            if (p.remoteSet) pc.addIceCandidate(ic) else p.pendingIce.add(ic)
        }
    }

    // ---------- UI state ----------

    private fun setStatus(s: String) {
        main.post { VoiceState.status = s }
    }

    private fun publish() {
        val list = peers.values.sortedBy { it.name.lowercase() }.map {
            PeerInfo(it.id, it.name, it.volume.toFloat(), it.level > 0.03, it.state, it.muted, it.localMute, it.color)
        }
        val mine = myLevel > 0.03 && !VoiceState.myMuted
        main.post {
            VoiceState.peers = list
            VoiceState.mySpeaking = mine
        }
    }

    // Reads how loud each person is, for the "speaking" glow.
    private fun pollLevels() {
        for (p in peers.values.toList()) {
            val pc = p.pc ?: continue
            try {
                pc.getStats(RTCStatsCollectorCallback { report ->
                    var rem = 0.0
                    var loc = 0.0
                    for (s in report.statsMap.values) {
                        val kind = s.members["kind"]
                        if (kind != "audio") continue
                        val lv = (s.members["audioLevel"] as? Double) ?: continue
                        if (s.type == "inbound-rtp") rem = lv
                        if (s.type == "media-source") loc = lv
                    }
                    post {
                        p.level = rem
                        myLevel = loc
                        publish()
                    }
                })
            } catch (e: Throwable) {
            }
        }
    }
}
