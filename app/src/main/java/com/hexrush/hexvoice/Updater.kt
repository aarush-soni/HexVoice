package com.hexrush.hexvoice

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class UpdateInfo(
    val version: String,
    val notes: String,
    val downloadUrl: String,
    val pageUrl: String
)

// Looks for a newer version on GitHub when the app opens.
// Nothing is sent except a normal web request to GitHub.
object Updater {

    // Public repository that hosts the releases.
    const val REPO = "aarush-soni/HexVoice"
    private const val SAFE_PREFIX = "https://github.com/$REPO/"

    // Set when a newer version exists and the user has not dismissed it.
    var available by mutableStateOf<UpdateInfo?>(null)
        private set

    // "", "checking", "latest", "failed"
    var state by mutableStateOf("")
        private set

    private var dismissedThisRun = false
    private var started = false

    fun installedVersion(context: Context): String = try {
        context.packageManager
            .getPackageInfo(context.packageName, 0).versionName ?: "0"
    } catch (e: Exception) {
        "0"
    }

    // 1 if a is newer than b, -1 if older, 0 if the same.
    fun compare(a: String, b: String): Int {
        fun parts(s: String): List<Int> =
            s.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-').substringBefore('+')
                .split('.')
                .map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }
            val q = y.getOrElse(i) { 0 }
            if (p != q) return if (p > q) 1 else -1
        }
        return 0
    }

    // Called once when the app opens. Quiet if there is nothing to show.
    fun checkOnStart(context: Context) {
        if (started) return
        started = true
        check(context, manual = false)
    }

    fun check(context: Context, manual: Boolean) {
        val app = context.applicationContext
        if (manual) dismissedThisRun = false
        state = "checking"
        Thread {
            try {
                val conn = URL(
                    "https://api.github.com/repos/$REPO/releases/latest"
                ).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "HexVoice-Android")
                conn.setRequestProperty("Connection", "close")
                if (conn.responseCode != 200) {
                    // 404 = no release yet.
                    state = if (conn.responseCode == 404) "latest" else "failed"
                    conn.disconnect()
                    return@Thread
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val j = JSONObject(body)
                val tag = j.optString("tag_name", "")
                if (tag.isEmpty()) {
                    state = "failed"
                    return@Thread
                }
                val page = j.optString("html_url", "")
                var apk = ""
                val assets = j.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name").endsWith(".apk")) {
                            apk = a.optString("browser_download_url", "")
                            break
                        }
                    }
                }
                if (compare(tag, installedVersion(app)) > 0) {
                    val info = UpdateInfo(
                        tag.removePrefix("v"),
                        j.optString("body", "").trim(),
                        apk, page
                    )
                    state = "update"
                    if (manual || !dismissedThisRun) available = info
                } else {
                    state = "latest"
                }
            } catch (e: Exception) {
                state = "failed"
            }
        }.start()
    }

    fun dismiss() {
        dismissedThisRun = true
        available = null
    }

    // Only ever opens an address inside HexCast's own GitHub repository.
    fun open(context: Context, info: UpdateInfo) {
        val url = listOf(info.downloadUrl, info.pageUrl)
            .firstOrNull { it.startsWith(SAFE_PREFIX) }
            ?: "https://github.com/$REPO/releases/latest"
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // no browser: nothing to do
        }
    }
}

@Composable
fun UpdateDialog() {
    val info = Updater.available ?: return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { Updater.dismiss() },
        title = { Text("Update available: version ${info.version}") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "A newer HexVoice is ready. Tap DOWNLOAD, then open the " +
                        "downloaded file to install it. Your settings stay.",
                    fontSize = 14.sp
                )
                if (info.notes.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("What's new", fontSize = 13.sp)
                    Text(info.notes.take(1200), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Updater.open(context, info)
                Updater.dismiss()
            }) { Text("DOWNLOAD") }
        },
        dismissButton = {
            TextButton(onClick = { Updater.dismiss() }) { Text("LATER") }
        }
    )
}
