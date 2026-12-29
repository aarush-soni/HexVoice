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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    var color by remember { mutableStateOf(prefs.getInt("color", 0)) }
    var code by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<String?>(null) }
    var splash by remember { mutableStateOf(true) }
    var tab by remember { mutableStateOf(0) }
    var recent by remember {
        mutableStateOf(
            (prefs.getString("recent", "") ?: "").split(",").filter { it.isNotBlank() }
        )
    }
    LaunchedEffect(Unit) { VoiceState.sounds = prefs.getBoolean("sounds", true) }

    fun saveRecent(list: List<String>) {
        recent = list
        prefs.edit().putString("recent", list.joinToString(",")).apply()
    }

    fun start(room: String) {
        val n = name.trim().ifEmpty { "Player" }
        VoiceState.myColor = color
        VoiceState.joinMuted = prefs.getBoolean("join_muted", false)
        VoiceState.pttDefault = prefs.getBoolean("ptt_default", false)
        if (prefs.getBoolean("keep_recent", true)) {
            saveRecent((listOf(room) + recent.filter { it != room }).take(8))
        }
        prefs.edit().putString("name", n)
            .putInt("joined", prefs.getInt("joined", 0) + 1).apply()
        tab = 0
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
                                .imePadding()
                        ) {
                            Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                                Header()
                            }
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                when {
                                    tab == 1 -> Page {
                                        ProfileScreen(
                                            name = name,
                                            onName = {
                                                name = it.take(24)
                                                prefs.edit().putString("name", name).apply()
                                            },
                                            color = color,
                                            onColor = {
                                                color = it
                                                prefs.edit().putInt("color", it).apply()
                                            },
                                            prefs = prefs
                                        )
                                    }
                                    tab == 2 -> Page {
                                        SettingsScreen(
                                            prefs = prefs,
                                            onClearRecent = { saveRecent(emptyList()) }
                                        )
                                    }
                                    VoiceState.inRoom -> RoomHost(color)
                                    else -> Page {
                                        HomeScreen(
                                            name = name,
                                            code = code,
                                            onCode = {
                                                code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(12)
                                            },
                                            onCreate = { join(newCode()) },
                                            onJoin = { join(code) },
                                            recent = recent,
                                            onRecent = { join(it) },
                                            onDeleteRecent = { r -> saveRecent(recent.filter { it != r }) },
                                            onClearRecent = { saveRecent(emptyList()) },
                                            onGoProfile = { tab = 1 }
                                        )
                                    }
                                }
                            }
                            BottomBar(tab, VoiceState.inRoom) { tab = it }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        content()
        Text(
            "A Hexeck Production",
            color = Muted, fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BottomBar(tab: Int, inRoom: Boolean, onTab: (Int) -> Unit) {
    val labels = listOf(if (inRoom) "In room" else "Voice", "Profile", "Settings")
    Row(
        Modifier
            .fillMaxWidth()
            .background(Panel)
            .navigationBarsPadding()
            .height(56.dp)
    ) {
        for (i in labels.indices) {
            val on = tab == i
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onTab(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier
                        .width(if (on) 26.dp else 8.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (i == 0 && inRoom) Green else if (on) Crimson else Edge
                        )
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    labels[i],
                    color = if (on) Color.White else Muted,
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun RoomHost(myColor: Int) {
    var sub by remember { mutableStateOf(0) }
    DisposableEffect(sub) {
        VoiceState.chatOpen = sub == 1
        if (sub == 1) VoiceState.unread = 0
        onDispose { VoiceState.chatOpen = false }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Panel)
                .border(1.dp, Edge, RoundedCornerShape(14.dp))
        ) {
            SubTab("VOICE", sub == 0, Modifier.weight(1f)) { sub = 0 }
            SubTab(
                if (VoiceState.unread > 0) "CHAT (${VoiceState.unread})" else "CHAT",
                sub == 1, Modifier.weight(1f)
            ) { sub = 1 }
        }
        Spacer(Modifier.height(8.dp))
        if (sub == 0) Page { RoomScreen(myColor) } else ChatPane()
    }
}

@Composable
private fun SubTab(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .padding(4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (on) Crimson else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (on) Color.White else Muted)
    }
}

@Composable
private fun ChatPane() {
    var text by remember { mutableStateOf("") }
    val msgs = VoiceState.chat
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(msgs.asReversed(), key = { it.id }) { m -> ChatBubble(m) }
            if (msgs.isEmpty()) {
                item {
                    Text(
                        "No messages yet. Say hi! Chat is not saved. It disappears when everyone leaves.",
                        color = Muted, fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(300) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                maxLines = 3,
                placeholder = { Text("Message") }
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val t = text.trim()
                    if (t.isNotEmpty()) {
                        VoiceService.client?.sendChat(t)
                        text = ""
                    }
                },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Crimson),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(54.dp)
            ) { Text("SEND", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ChatBubble(m: ChatMsg) {
    val time = remember(m.ts) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.ts)) }
    val c = AvatarColors[m.color.coerceIn(0, AvatarColors.size - 1)]
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.82f)
                .clip(RoundedCornerShape(16.dp))
                .background(if (m.mine) Color(0xFF5A1426) else Panel)
                .border(1.dp, Edge, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row {
                Text(
                    if (m.mine) "You" else m.name,
                    color = c, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(time, color = Muted, fontSize = 11.sp)
            }
            Text(m.text, fontSize = 15.sp)
        }
    }
}

@Composable
private fun ProfileScreen(
    name: String,
    onName: (String) -> Unit,
    color: Int,
    onColor: (Int) -> Unit,
    prefs: android.content.SharedPreferences
) {
    val rooms = remember(VoiceState.inRoom) { prefs.getInt("joined", 0) }
    val mins = remember(VoiceState.inRoom) { prefs.getLong("minutes", 0L) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(name.ifBlank { "Player" }, false, false, color, 64.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(name.ifBlank { "Player" }, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text("This is how friends see you.", color = Muted, fontSize = 12.sp)
            }
        }
    }
    Card {
        Text("USERNAME", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = name, onValueChange = onName, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text("What should friends call you?") }
        )
        Spacer(Modifier.height(14.dp))
        Text("AVATAR COLOR", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (i in AvatarColors.indices) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(AvatarColors[i])
                        .border(if (i == color) 3.dp else 0.dp, Color.White, CircleShape)
                        .clickable { onColor(i) }
                )
            }
        }
    }
    Card {
        Text("YOUR STATS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$rooms", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Crimson)
                Text("rooms joined", color = Muted, fontSize = 12.sp)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m",
                    fontSize = 26.sp, fontWeight = FontWeight.Black, color = Crimson
                )
                Text("time in voice", color = Muted, fontSize = 12.sp)
            }
        }
    }
    Text(
        "Your name and color are shown to friends in the room. They are saved on this phone only.",
        color = Muted, fontSize = 12.sp
    )
}

@Composable
private fun PrefSwitch(
    prefs: android.content.SharedPreferences,
    key: String,
    default: Boolean,
    title: String,
    desc: String,
    onChanged: (Boolean) -> Unit = {}
) {
    var on by remember { mutableStateOf(prefs.getBoolean(key, default)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(desc, color = Muted, fontSize = 12.sp)
        }
        Switch(
            checked = on,
            onCheckedChange = {
                on = it
                prefs.edit().putBoolean(key, it).apply()
                onChanged(it)
            },
            colors = SwitchDefaults.colors(checkedTrackColor = Crimson)
        )
    }
}

@Composable
private fun SettingsScreen(
    prefs: android.content.SharedPreferences,
    onClearRecent: () -> Unit
) {
    val ctx = LocalContext.current
    Card {
        Text("IN A ROOM", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        PrefSwitch(
            prefs, "sounds", true, "Join and leave sounds",
            "A short beep when a friend joins or leaves."
        ) { VoiceState.sounds = it }
        Spacer(Modifier.height(14.dp))
        PrefSwitch(
            prefs, "join_muted", false, "Join with mic off",
            "You start muted, so nobody hears you by accident."
        )
        Spacer(Modifier.height(14.dp))
        PrefSwitch(
            prefs, "ptt_default", false, "Push to talk by default",
            "Friends hear you only while you hold the talk button."
        )
    }
    Card {
        Text("RECENT ROOMS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        PrefSwitch(
            prefs, "keep_recent", true, "Remember recent rooms",
            "Shows your last rooms on the Voice tab so you can rejoin fast."
        ) { if (!it) onClearRecent() }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onClearRecent,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) { Text("CLEAR RECENT ROOMS") }
    }
    Card {
        Text("HOW TO USE", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        for (t in listOf(
            "1. Set your username on the Profile tab.",
            "2. On the Voice tab tap CREATE ROOM, then INVITE FRIENDS.",
            "3. Friends open HexVoice (or HexCast's Voice tab), type the code and tap JOIN.",
            "4. Use the CHAT tab inside a room to send messages.",
            "5. Use headphones so friends do not hear an echo.",
            "6. You can leave this screen. The voice chat keeps running. Use the notification to mute or leave."
        )) {
            Text(t, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
    Card {
        Text("ABOUT", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("HexVoice ${Updater.installedVersion(ctx)}", fontWeight = FontWeight.Bold)
        val st = when (Updater.state) {
            "checking" -> "Checking..."
            "latest" -> "You have the latest version."
            "failed" -> "Could not check. Try again later."
            else -> ""
        }
        if (st.isNotEmpty()) Text(st, color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { Updater.check(ctx, true) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) { Text("CHECK FOR UPDATES") }
        TextButton(onClick = {
            ctx.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://github.com/${Updater.REPO}/blob/main/PRIVACY.md")
                )
            )
        }) { Text("Privacy policy", color = Crimson) }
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
    code: String,
    onCode: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    recent: List<String>,
    onRecent: (String) -> Unit,
    onDeleteRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onGoProfile: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable { onGoProfile() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (name.isBlank()) "Joining as Player" else "Joining as $name",
            color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f)
        )
        Text("CHANGE", color = Crimson, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "RECENT ROOMS", color = Muted, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClearRecent) {
                    Text("CLEAR ALL", color = Crimson, fontSize = 12.sp)
                }
            }
            for (r in recent) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(r, fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { onRecent(r) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(36.dp)
                    ) { Text("JOIN", fontSize = 12.sp) }
                    TextButton(onClick = { onDeleteRecent(r) }) {
                        Text("DELETE", color = Crimson, fontSize = 12.sp)
                    }
                }
            }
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
private fun RoomScreen(myColor: Int) {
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
        PersonRow("You", VoiceState.mySpeaking, VoiceState.myMuted, "", null, myColor)
        for (p in VoiceState.peers) {
            Spacer(Modifier.height(12.dp))
            PersonRow(p.name, p.speaking, p.muted, p.state, p, p.color)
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
private fun Avatar(name: String, speaking: Boolean, muted: Boolean, colorIdx: Int, dp: Dp = 46.dp) {
    val ring by animateColorAsState(
        if (speaking && !muted) Green else Color.Transparent, tween(150), label = "ring"
    )
    val c = AvatarColors[colorIdx.coerceIn(0, AvatarColors.size - 1)]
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
    peer: PeerInfo?,
    colorIdx: Int
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(name, speaking, muted, colorIdx)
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
