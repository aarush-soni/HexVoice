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
import androidx.compose.foundation.horizontalScroll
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
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import java.security.SecureRandom

private val Bg = Color(0xFF0B0B10)
private val Panel = Color(0xFF16161D)
private val Crimson = Color(0xFFE51E46)
private val Muted = Color(0xFF9A9AA8)
private val Green = Color(0xFF2ECC71)
private val Edge = Color(0xFF26262F)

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
    var splash by remember { mutableStateOf(true) }
    var recent by remember {
        mutableStateOf(
            (prefs.getString("recent", "") ?: "").split(",").filter { it.isNotBlank() }
        )
    }
    LaunchedEffect(Unit) { VoiceState.sounds = prefs.getBoolean("sounds", true) }

    fun start(room: String) {
        val n = name.trim().ifEmpty { "Player" }
        recent = (listOf(room) + recent.filter { it != room }).take(5)
        prefs.edit().putString("name", n)
            .putString("recent", recent.joinToString(",")).apply()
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

    LaunchedEffect(Unit) {
        delay(2100)
        splash = false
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
            Crossfade(targetState = splash, animationSpec = tween(450), label = "splash") { showSplash ->
                if (showSplash) {
                    SplashScreen()
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1A0D14), Bg),
                                    endY = 900f
                                )
                            )
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Header()
                            if (VoiceState.inRoom) {
                                RoomScreen()
                            } else {
                                HomeScreen(
                                    name = name,
                                    onName = { name = it },
                                    code = code,
                                    onCode = {
                                        code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(12)
                                    },
                                    onCreate = { join(newCode()) },
                                    onJoin = { join(code) },
                                    recent = recent,
                                    onRecent = { join(it) },
                                    sounds = VoiceState.sounds,
                                    onSounds = {
                                        VoiceState.sounds = it
                                        prefs.edit().putBoolean("sounds", it).apply()
                                    }
                                )
                            }
                            Text(
                                "Version ${Updater.installedVersion(ctx)}  ·  A Hexeck Production",
                                color = Muted, fontSize = 11.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { go = true }
    val scale by animateFloatAsState(
        if (go) 1f else 0.55f, tween(900, easing = FastOutSlowInEasing), label = "scale"
    )
    val a by animateFloatAsState(if (go) 1f else 0f, tween(700), label = "a")
    val textA by animateFloatAsState(
        if (go) 1f else 0f, tween(700, delayMillis = 600), label = "ta"
    )
    val glow by animateFloatAsState(
        if (go) 0.45f else 0f, tween(1400), label = "glow"
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(Crimson.copy(alpha = glow * 0.5f), Bg),
                    radius = 900f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.graphicsLayer {
                    scaleX = scale; scaleY = scale; alpha = a
                }
            ) { HexLogo(150.dp) }
            Spacer(Modifier.height(22.dp))
            Text(
                "HexVoice", fontSize = 34.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.alpha(textA)
            )
            Text(
                "Talk. Play. Together.", color = Muted, fontSize = 14.sp,
                modifier = Modifier.alpha(textA)
            )
        }
        Text(
            "A Hexeck Production", color = Muted, fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 40.dp)
                .alpha(textA)
        )
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HexLogo(44.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text("HexVoice", fontSize = 26.sp, fontWeight = FontWeight.Black)
            Text("Voice chat for gaming with friends", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .border(1.dp, Edge, RoundedCornerShape(20.dp))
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
    onJoin: () -> Unit,
    recent: List<String>,
    onRecent: (String) -> Unit,
    sounds: Boolean,
    onSounds: (Boolean) -> Unit
) {
    Card {
        Text("YOUR NAME", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = name, onValueChange = { onName(it.take(24)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text("What should friends call you?") }
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF8E1230), Crimson)))
            .padding(18.dp)
    ) {
        Column {
            Text("Start a room", fontSize = 20.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(4.dp))
            Text(
                "You get a code. Send it to your friends and they can join in seconds.",
                color = Color(0xFFFFD9E0), fontSize = 13.sp
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White, contentColor = Color(0xFF8E1230)
                ),
                shape = RoundedCornerShape(14.dp)
            ) { Text("CREATE ROOM", fontWeight = FontWeight.Black) }
        }
    }
    Card {
        Text("Join a room", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = code, onValueChange = onCode, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text("Room code") }
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onJoin,
            enabled = code.length >= 6,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("JOIN", fontWeight = FontWeight.Bold) }
    }
    if (recent.isNotEmpty()) {
        Card {
            Text("RECENT ROOMS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (r in recent) {
                    OutlinedButton(
                        onClick = { onRecent(r) },
                        shape = RoundedCornerShape(12.dp)
                    ) { Text(r, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Join and leave sounds", fontWeight = FontWeight.Bold)
                Text(
                    "A short beep when a friend joins or leaves.",
                    color = Muted, fontSize = 12.sp
                )
            }
            Switch(
                checked = sounds, onCheckedChange = onSounds,
                colors = SwitchDefaults.colors(checkedTrackColor = Crimson)
            )
        }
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
        Text("ROOM CODE", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                VoiceState.room, fontSize = 38.sp, fontWeight = FontWeight.Black,
                color = Crimson, modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("HexVoice room", VoiceState.room))
                },
                shape = RoundedCornerShape(12.dp)
            ) { Text("COPY") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Green))
            Spacer(Modifier.width(8.dp))
            Text(VoiceState.status, color = Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        Button(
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
            modifier = Modifier.fillMaxWidth().height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF26262F)),
            shape = RoundedCornerShape(12.dp)
        ) { Text("INVITE FRIENDS", fontWeight = FontWeight.Bold) }
    }

    Card {
        Text("IN THE ROOM", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        PersonRow("You", VoiceState.mySpeaking, VoiceState.myMuted, "", null)
        for (p in VoiceState.peers) {
            Spacer(Modifier.height(12.dp))
            PersonRow(p.name, p.speaking, p.muted, p.state, p)
        }
        if (VoiceState.peers.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("Waiting for friends to join...", color = Muted, fontSize = 13.sp)
        }
    }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Push to talk", fontWeight = FontWeight.Bold)
                Text(
                    "Your mic stays off until you hold the button. Great for noisy rooms.",
                    color = Muted, fontSize = 12.sp
                )
            }
            Switch(
                checked = VoiceState.ptt,
                onCheckedChange = {
                    VoiceState.ptt = it
                    VoiceService.client?.setMuted(it)
                },
                colors = SwitchDefaults.colors(checkedTrackColor = Crimson)
            )
        }
        if (VoiceState.ptt) {
            Spacer(Modifier.height(12.dp))
            TalkButton()
        }
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!VoiceState.ptt) {
            Button(
                onClick = { VoiceService.client?.setMuted(!VoiceState.myMuted) },
                modifier = Modifier.weight(1f).height(54.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (VoiceState.myMuted) Crimson else Color(0xFF1F3A2B),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(16.dp)
            ) { Text(if (VoiceState.myMuted) "MIC OFF" else "MIC ON", fontWeight = FontWeight.Black) }
        }
        OutlinedButton(
            onClick = { VoiceAudio.setSpeaker(ctx, !VoiceState.speaker) },
            modifier = Modifier.weight(1f).height(54.dp),
            shape = RoundedCornerShape(16.dp)
        ) { Text(if (VoiceState.speaker) "SPEAKER" else "HEADSET", fontWeight = FontWeight.Bold) }
    }
    Button(
        onClick = { VoiceService.client?.setDeafen(!VoiceState.deafened) },
        modifier = Modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (VoiceState.deafened) Crimson else Color(0xFF26262F),
            contentColor = Color.White
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(
            if (VoiceState.deafened) "DEAFENED (TAP TO HEAR AGAIN)" else "DEAFEN (STOP HEARING EVERYONE)",
            fontWeight = FontWeight.Bold, fontSize = 13.sp
        )
    }
    Button(
        onClick = { VoiceService.requestLeave(ctx) },
        modifier = Modifier.fillMaxWidth().height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Crimson),
        shape = RoundedCornerShape(16.dp)
    ) { Text("LEAVE ROOM", fontWeight = FontWeight.Black) }
    Text(
        "You can leave this screen. The chat keeps running while you play.",
        color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TalkButton() {
    val haptic = LocalHapticFeedback.current
    val talking = !VoiceState.myMuted
    val bg by animateColorAsState(
        if (talking) Green else Color(0xFF26262F), tween(120), label = "ptt"
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        VoiceService.client?.setMuted(false)
                        tryAwaitRelease()
                        VoiceService.client?.setMuted(true)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (talking) "TALKING..." else "HOLD TO TALK",
            fontWeight = FontWeight.Black, fontSize = 18.sp,
            color = if (talking) Color.Black else Color.White
        )
    }
}

private val AvatarColors = listOf(
    Color(0xFFE51E46), Color(0xFF3B82F6), Color(0xFF8B5CF6),
    Color(0xFFF59E0B), Color(0xFF10B981), Color(0xFFEC4899)
)

@Composable
private fun Avatar(name: String, speaking: Boolean, muted: Boolean, dp: Dp = 46.dp) {
    val ring by animateColorAsState(
        if (speaking && !muted) Green else Color.Transparent, tween(150), label = "ring"
    )
    val c = AvatarColors[(name.hashCode() and 0x7fffffff) % AvatarColors.size]
    Box(
        Modifier
            .size(dp + 8.dp)
            .border(3.dp, ring, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(c.copy(alpha = if (muted) 0.35f else 1f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            name.trim().take(1).uppercase().ifEmpty { "?" },
            fontWeight = FontWeight.Black, fontSize = 18.sp
        )
    }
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
            Avatar(name, speaking, muted)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                val note = when {
                    muted -> "mic off"
                    speaking -> "speaking"
                    state == "connected" || state.isEmpty() -> ""
                    else -> state
                }
                if (note.isNotEmpty()) {
                    Text(
                        note,
                        color = if (note == "speaking") Green else Muted,
                        fontSize = 12.sp
                    )
                }
            }
            if (peer != null) {
                Text(
                    if (peer.localMuted) "muted for you" else "${(peer.volume * 100).toInt()}%",
                    color = Muted, fontSize = 12.sp
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { VoiceService.client?.setLocalMute(peer.id, !peer.localMuted) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(32.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
                ) { Text(if (peer.localMuted) "UNMUTE" else "MUTE", fontSize = 11.sp) }
            }
        }
        if (peer != null) {
            Slider(
                value = peer.volume,
                onValueChange = { VoiceService.client?.setVolume(peer.id, it) },
                valueRange = 0f..2f,
                colors = SliderDefaults.colors(
                    thumbColor = Crimson, activeTrackColor = Crimson
                )
            )
        }
    }
}
