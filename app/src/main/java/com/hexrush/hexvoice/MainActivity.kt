package com.hexrush.hexvoice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.security.SecureRandom

private val Bg = Color(0xFF0B0B10)
private val Panel = Color(0xFF16161D)
private val Crimson = Color(0xFFE51E46)
private val Muted = Color(0xFF9A9AA8)
private val Green = Color(0xFF2ECC71)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HexVoiceApp() }
    }
}

private fun newCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val r = SecureRandom()
    return (1..6).map { chars[r.nextInt(chars.length)] }.joinToString("")
}

private fun hasMic(c: Context) =
    c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun HexVoiceApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("hexvoice", Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("name", "") ?: "") }
    var code by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<String?>(null) }

    fun start(room: String) {
        val n = name.trim().ifEmpty { "Player" }
        prefs.edit().putString("name", n).apply()
        VoiceService.join(ctx, room, n)
    }

    val perms = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val room = pending
        pending = null
        if (room != null) {
            if (hasMic(ctx)) start(room)
            else VoiceState.error = "HexVoice needs the microphone to work."
        }
    }

    fun join(room: String) {
        VoiceState.error = null
        if (ServerConfig.BASE == "SERVER_NOT_SET") {
            VoiceState.error = "This build has no server address yet."
            return
        }
        if (hasMic(ctx)) {
            start(room)
        } else {
            pending = room
            val list = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
            perms.launch(list.toTypedArray())
        }
    }

    LaunchedEffect(Unit) { Updater.checkOnStart(ctx) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Crimson, background = Bg, surface = Panel,
            onBackground = Color.White, onSurface = Color.White,
            onPrimary = Color.White
        )
    ) {
        UpdateDialog()
        Surface(Modifier.fillMaxSize(), color = Bg, contentColor = Color.White) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("HexVoice", fontSize = 28.sp, fontWeight = FontWeight.Black)
                Text(
                    "Voice chat for gaming with friends.",
                    color = Muted, fontSize = 14.sp
                )
                if (VoiceState.inRoom) {
                    RoomScreen()
                } else {
                    HomeScreen(
                        name = name,
                        onName = { name = it },
                        code = code,
                        onCode = { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(12) },
                        onCreate = { join(newCode()) },
                        onJoin = { join(code) }
                    )
                }
                Text(
                    "Version ${Updater.installedVersion(ctx)}",
                    color = Muted, fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Panel)
            .padding(16.dp)
    ) { content() }
}

@Composable
private fun HomeScreen(
    name: String,
    onName: (String) -> Unit,
    code: String,
    onCode: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit
) {
    Card {
        Text("Your name", color = Muted, fontSize = 12.sp)
        OutlinedTextField(
            value = name, onValueChange = { onName(it.take(24)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("What should friends call you?") }
        )
    }
    Card {
        Text("Start a room", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "You get a code. Send it to your friends so they can join.",
            color = Muted, fontSize = 13.sp
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onCreate,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Crimson),
            shape = RoundedCornerShape(12.dp)
        ) { Text("CREATE ROOM", fontWeight = FontWeight.Bold) }
    }
    Card {
        Text("Join a room", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = code, onValueChange = onCode, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Room code") }
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onJoin,
            enabled = code.length >= 6,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) { Text("JOIN") }
    }
    val err = VoiceState.error
    if (err != null) Text(err, color = Crimson, fontSize = 13.sp)
    Text(
        "Tip: use headphones so friends do not hear an echo.",
        color = Muted, fontSize = 12.sp
    )
}

@Composable
private fun RoomScreen() {
    val ctx = LocalContext.current
    Card {
        Text("Room code", color = Muted, fontSize = 12.sp)
        Text(
            VoiceState.room, fontSize = 34.sp, fontWeight = FontWeight.Black,
            color = Crimson
        )
        Text(VoiceState.status, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                val text = "Join my HexVoice room: ${VoiceState.room}\n" +
                    "Get the app: https://github.com/${Updater.REPO}/releases/latest"
                ctx.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, text),
                        "Invite friends"
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) { Text("INVITE FRIENDS") }
    }

    Card {
        PersonRow("You", VoiceState.mySpeaking, VoiceState.myMuted, "", null)
        for (p in VoiceState.peers) {
            Spacer(Modifier.height(10.dp))
            PersonRow(p.name, p.speaking, p.muted, p.state, p)
        }
        if (VoiceState.peers.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Waiting for friends to join...", color = Muted, fontSize = 13.sp)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = { VoiceService.client?.setMuted(!VoiceState.myMuted) },
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (VoiceState.myMuted) Crimson else Panel
            ),
            shape = RoundedCornerShape(12.dp)
        ) { Text(if (VoiceState.myMuted) "UNMUTE" else "MUTE", fontWeight = FontWeight.Bold) }
        OutlinedButton(
            onClick = { VoiceAudio.setSpeaker(ctx, !VoiceState.speaker) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp)
        ) { Text(if (VoiceState.speaker) "SPEAKER" else "EARPIECE / HEADSET") }
    }
    Button(
        onClick = { VoiceService.requestLeave(ctx) },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = Crimson),
        shape = RoundedCornerShape(12.dp)
    ) { Text("LEAVE ROOM", fontWeight = FontWeight.Bold) }
    Text(
        "You can leave this screen. The chat keeps running while you play.",
        color = Muted, fontSize = 12.sp
    )
}

@Composable
private fun PersonRow(
    name: String,
    speaking: Boolean,
    muted: Boolean,
    state: String,
    peer: PeerInfo?
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(if (speaking) Green else Color(0xFF3A3A46))
            )
            Spacer(Modifier.size(10.dp))
            Text(name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            val note = when {
                muted -> "muted"
                state == "connected" || state.isEmpty() -> ""
                else -> state
            }
            if (note.isNotEmpty()) Text(note, color = Muted, fontSize = 12.sp)
        }
        if (peer != null) {
            Slider(
                value = peer.volume,
                onValueChange = { VoiceService.client?.setVolume(peer.id, it) },
                valueRange = 0f..2f
            )
        }
    }
}
