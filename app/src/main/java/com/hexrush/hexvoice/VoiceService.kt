package com.hexrush.hexvoice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

// Keeps the voice chat alive while you play another app.
class VoiceService : Service() {

    companion object {
        private const val CHANNEL = "hexvoice_room"
        private const val ACTION_LEAVE = "com.hexrush.hexvoice.LEAVE"
        private const val ACTION_MUTE = "com.hexrush.hexvoice.MUTE"
        var client: VoiceClient? = null
        private var startedAt = 0L

        fun join(c: Context, room: String, name: String) {
            VoiceState.error = null
            VoiceState.room = room
            c.startForegroundService(
                Intent(c, VoiceService::class.java)
                    .putExtra("room", room)
                    .putExtra("name", name)
            )
        }

        fun requestLeave(c: Context) {
            c.startService(Intent(c, VoiceService::class.java).setAction(ACTION_LEAVE))
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_LEAVE) {
            shutdown()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_MUTE) {
            client?.setMuted(!VoiceState.myMuted)
            return START_NOT_STICKY
        }
        val room = intent?.getStringExtra("room") ?: return START_NOT_STICKY
        val name = intent.getStringExtra("name") ?: "Player"
        if (client != null) return START_NOT_STICKY

        val n = notification(room)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1, n)
        }
        startedAt = System.currentTimeMillis()
        VoiceAudio.enter(this)
        VoiceState.reset()
        VoiceState.inRoom = true
        VoiceState.room = room
        client = VoiceClient(applicationContext).also { it.start(room, name) }
        return START_NOT_STICKY
    }

    private fun notification(room: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Voice room", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val leave = PendingIntent.getService(
            this, 1,
            Intent(this, VoiceService::class.java).setAction(ACTION_LEAVE),
            PendingIntent.FLAG_IMMUTABLE
        )
        val mute = PendingIntent.getService(
            this, 2,
            Intent(this, VoiceService::class.java).setAction(ACTION_MUTE),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setContentTitle("HexVoice")
            .setContentText("In room $room")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Mute / Unmute", mute).build())
            .addAction(Notification.Action.Builder(null, "Leave", leave).build())
            .setOngoing(true)
            .build()
    }

    private fun shutdown() {
        client?.stop()
        client = null
        VoiceAudio.exit(this)
        try {
            val mins = (System.currentTimeMillis() - startedAt) / 60000L
            val pr = getSharedPreferences("hexvoice", Context.MODE_PRIVATE)
            pr.edit().putLong("minutes", pr.getLong("minutes", 0L) + mins).apply()
        } catch (e: Throwable) {
        }
        VoiceState.reset()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (client != null) shutdown()
        super.onDestroy()
    }
}
