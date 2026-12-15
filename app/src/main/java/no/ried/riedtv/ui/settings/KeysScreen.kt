package no.ried.riedtv.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.ried.riedtv.RiedApp
import no.ried.riedtv.data.suggest.omdbCheckUrl
import no.ried.riedtv.data.suggest.tmdbCheckUrl
import no.ried.riedtv.service.KeysServer
import no.ried.riedtv.ui.theme.RiedButton
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts

private enum class KeyCheck(val label: String, val color: Color) {
    Unset("not set", RiedColors.Dim), Saved("saved", RiedColors.Ink), Checking("checking…", RiedColors.Ink), Ok("✓ works", RiedColors.Green),
    Bad("✗ rejected", RiedColors.Red), Offline("saved · can't check (offline)", RiedColors.Dim),
    Limit("✓ works · today's limit used up (back tomorrow)", RiedColors.Green),
}

/** QR code as a crisp bitmap (one pixel per module; scaled up with nearest-neighbour). */
fun qrBitmap(text: String): ImageBitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(com.google.zxing.EncodeHintType.MARGIN to 1))
    val bmp = android.graphics.Bitmap.createBitmap(m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888)
    for (x in 0 until m.width) for (y in 0 until m.height) bmp.setPixel(x, y, if (m[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
    return bmp.asImageBitmap()
}

/**
 * Settings → Suggestion keys: a QR to a page on this TV (only while this screen is open) where the phone pastes the
 * OMDb and TMDB keys; each key is then tested once and shown as ✓ / ✗.
 */
@Composable
fun KeysScreen(slideIn: Boolean) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as RiedApp
    val scope = rememberCoroutineScope()
    val omdb by app.prefs.omdbKey.collectAsStateWithLifecycle(null)
    val tmdb by app.prefs.tmdbKey.collectAsStateWithLifecycle(null)
    var omdbCheck by remember { mutableStateOf<KeyCheck?>(null) }
    var tmdbCheck by remember { mutableStateOf<KeyCheck?>(null) }
    var url by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }

    suspend fun check(u: String): KeyCheck = withContext(Dispatchers.IO) {
        runCatching { app.http.newCall(okhttp3.Request.Builder().url(u).build()).execute().use { r ->
            val body = r.body?.string().orEmpty()
            when {
                no.ried.riedtv.data.suggest.omdbLimitReached(r.code, body) -> KeyCheck.Limit
                r.isSuccessful && !body.contains("\"Response\":\"False\"") -> KeyCheck.Ok
                else -> KeyCheck.Bad
            }
        } }.getOrDefault(KeyCheck.Offline)
    }

    // Latest key values for the server's status callback (it runs on its own thread).
    val latest = remember { arrayOf<String?>(null, null) }
    latest[0] = omdb; latest[1] = tmdb
    DisposableEffect(Unit) {
        val server = KeysServer(status = { (latest[0] != null) to (latest[1] != null) }) { o, t ->
            // Saved right here, on the server's thread, before the phone is told "sent": leaving this screen at once can't lose them.
            kotlinx.coroutines.runBlocking { app.prefs.setSuggestKeys(o, t) }
            scope.launch {
                if (o != null) { omdbCheck = KeyCheck.Checking; omdbCheck = check(omdbCheckUrl(o)) }
                if (t != null) { tmdbCheck = KeyCheck.Checking; tmdbCheck = check(tmdbCheckUrl(t)) }
                app.suggest.ensureFresh() // new keys → build the film list now
            }
        }
        val ip = no.ried.riedtv.data.net.readNetworkStatus(ctx).ip
        if (ip == null) error = true // no network address to show: don't listen at all
        else runCatching { server.start(bindIp = ip) }.onSuccess { token -> url = "http://$ip:8765/$token" }.onFailure { error = true }
        onDispose { server.stop() }
    }

    val focus = remember { FocusRequester() }
    PanelFrame(slideIn) {
        Text("SUGGESTION KEYS", color = RiedColors.Ink, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = 3.sp)
        Text("Scan with your phone. The page shows where to get the two free keys and lets you paste them here.",
            color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 24.sp, lineHeight = 30.sp)
        Box(Modifier.padding(vertical = 8.dp).background(Color.White, RoundedCornerShape(14.dp)).padding(14.dp), contentAlignment = Alignment.Center) {
            val u = url
            if (u != null) {
                val qr = remember(u) { qrBitmap(u) }
                Image(qr, "QR code", Modifier.size(300.dp), filterQuality = FilterQuality.None)
            } else Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                Text(if (error) "No network" else "…", color = Color.Black, fontFamily = RiedFonts.Ui, fontSize = 26.sp)
            }
        }
        url?.let { Text(it, color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 24.sp) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            KeyRow("OMDb · IMDb + Rotten Tomatoes", omdbCheck ?: if (omdb != null) KeyCheck.Saved else KeyCheck.Unset)
            KeyRow("TMDB · streaming dates", tmdbCheck ?: if (tmdb != null) KeyCheck.Saved else KeyCheck.Unset)
        }
        // Something focusable, so the pane keeps focus (Back/Left close it as usual).
        RiedButton(onClick = {
            scope.launch {
                omdb?.let { omdbCheck = KeyCheck.Checking; omdbCheck = check(omdbCheckUrl(it)) }
                tmdb?.let { tmdbCheck = KeyCheck.Checking; tmdbCheck = check(tmdbCheckUrl(it)) }
            }
        }, text = "Test saved keys", modifier = Modifier.padding(top = 10.dp).focusRequester(focus))
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun KeyRow(name: String, state: KeyCheck) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 25.sp)
        Text(state.label, color = state.color, fontFamily = RiedFonts.Ui, fontSize = 25.sp)
    }
}
