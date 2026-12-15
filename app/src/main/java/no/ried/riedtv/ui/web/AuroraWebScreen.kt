package no.ried.riedtv.ui.web

import android.annotation.SuppressLint
import android.view.KeyEvent
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import no.ried.riedtv.ui.theme.RiedFonts
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.home.Logo
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.animateFloat

const val AURORA_URL = "https://aurora.ried.no/"
private const val PILL_MS = 6000L
private const val PILL_FAINT = 0.3f
private const val PILL_FAINT_MS = 4000L

/**
 * aurora.ried.no full screen, view-only. "◀ Back" pill top-right fades to faint 6 s after the page shows, then out (screensaver feel) and
 * comes back on any key; Up/Down scroll the page; remote Back always returns home.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuroraWebScreen(onBack: () -> Unit, url: String = AURORA_URL) {
    val context = LocalContext.current
    var lastKey by remember { mutableIntStateOf(0) }
    var pillLevel by remember { mutableStateOf(1f) } // 1 = shown, then faint, then gone
    var loading by remember { mutableStateOf(true) }
    // Stays 6 s after the page appears (the time spent loading doesn't count) and after each key press.
    // Shown, then fades to faint after 6 s, then disappears 4 s later. Any key brings it back.
    LaunchedEffect(lastKey, loading) {
        pillLevel = 1f; if (loading) return@LaunchedEffect
        delay(PILL_MS); pillLevel = PILL_FAINT
        delay(PILL_FAINT_MS); pillLevel = 0f
    }
    val pillAlpha by animateFloatAsState(pillLevel, tween(900), label = "pill")

    var failed by remember { mutableStateOf(false) }
    // WebView can throw while its provider is updating; never let that take down HOME.
    val web = remember {
        runCatching { WebView(context) }.getOrNull()?.apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(v: WebView?, u: String?, f: android.graphics.Bitmap?) { loading = true }
                override fun onPageCommitVisible(v: WebView?, u: String?) { if (!failed) loading = false }
                override fun onPageFinished(v: WebView?, u: String?) { if (!failed) loading = false }
                override fun onReceivedError(v: WebView?, r: android.webkit.WebResourceRequest?, e: android.webkit.WebResourceError?) {
                    if (r?.isForMainFrame == true) { failed = true; loading = false }
                }
            }
            setBackgroundColor(android.graphics.Color.BLACK)
            isFocusable = true; isFocusableInTouchMode = true
            setOnKeyListener { _, code, ev ->
                if (ev.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                lastKey++
                when (code) {
                    KeyEvent.KEYCODE_BACK -> { onBack(); true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> { scrollBy(0, 300); true }
                    KeyEvent.KEYCODE_DPAD_UP -> { scrollBy(0, -300); true }
                    else -> true // view-only: swallow other keys, they just wake the pill
                }
            }
            loadUrl(url)
        }
    }
    DisposableEffect(Unit) { onDispose { web?.stopLoading(); web?.destroy() } }
    if (web == null) { LaunchedEffect(Unit) { onBack() }; return }
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ web }, Modifier.fillMaxSize().alpha(if (loading || failed) 0f else 1f))
        if (loading || failed) no.ried.riedtv.ui.theme.LoadingScreen(Modifier.align(Alignment.Center),
            message = if (failed) "No internet — press Back" else null)
        // Same slot as the home top bar's aurora chip + clock: Back (fades) then the clock (stays).
        androidx.compose.foundation.layout.Row(
            Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp),
        ) {
            Box(
                Modifier.alpha(pillAlpha).height(64.dp)
                    .background(Color(0xE6080E14), no.ried.riedtv.ui.theme.RiedFocus.Shape)
                    .border(1.dp, RiedColors.Glass2, no.ried.riedtv.ui.theme.RiedFocus.Shape)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("◀  Back", color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 27.sp)
            }
            // The same clock as the home screen, in exactly the same spot (no backing box: its padding shifted it).
            no.ried.riedtv.ui.home.Clock()
        }
    }
    LaunchedEffect(Unit) { web.requestFocus() }
}

@Composable
private fun glowPulse(): Float {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "load")
    val v by t.animateFloat(0.2f, 1.2f, androidx.compose.animation.core.infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "g")
    return v
}
