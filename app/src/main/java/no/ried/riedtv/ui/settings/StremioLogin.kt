package no.ried.riedtv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.ried.riedtv.ui.theme.RiedButton
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import no.ried.riedtv.data.stremio.LinkCode
import no.ried.riedtv.data.stremio.StremioApi
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts

/**
 * Stremio sign-in via link code (works with Facebook accounts): shows code + QR, polls until approved.
 * [signedIn] is true when an authKey is already stored.
 */
@Composable
fun StremioLogin(api: StremioApi, signedIn: Boolean, expired: Boolean, onAuth: (String) -> Unit, onSignOut: () -> Unit, onClose: () -> Unit) {
    var link by remember { mutableStateOf<LinkCode?>(null) }
    var status by remember { mutableStateOf(if (expired) "Stremio: sign in again" else "") }
    var attempt by remember { mutableStateOf(0) }
    val focus = remember { FocusRequester() }

    if (!signedIn || expired) LaunchedEffect(attempt) {
        link = null; status = "Getting a code…"
        val l = api.createLink()
        if (l == null) { status = "No connection to Stremio. Try again."; return@LaunchedEffect }
        link = l; status = "Waiting for approval…"
        repeat(100) { // ~5 min
            delay(3000)
            api.readLink(l.code)?.let { onAuth(it); status = "Signed in ✓"; return@LaunchedEffect }
        }
        status = "Code expired."
    }

    Box(Modifier.fillMaxSize().background(Color(0xF0030609)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(26.dp)) {
            if (expired) Text("Stremio: sign in again", color = RiedColors.Red, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 28.sp)
            Text("STREMIO ACCOUNT", color = RiedColors.Ink, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = 4.sp)
            if (signedIn && !expired) {
                Text("Signed in. Continue watching comes from this account.", color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 26.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RiedButton(onClick = onClose, text = "Done", modifier = Modifier.focusRequester(focus))
                    RiedButton(onClick = onSignOut, text = "Sign out")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(300.dp).clip(RoundedCornerShape(16.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                        link?.let { AsyncImage(it.qrUrl, "QR code", modifier = Modifier.size(280.dp)) }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("1. Log in at web.stremio.com (Facebook is fine)", color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontSize = 26.sp)
                        Text("2. Scan the QR code, or open", color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontSize = 26.sp)
                        Text(link?.link ?: "…", color = RiedColors.Green, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                        Text("3. Approve — this screen closes by itself", color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontSize = 26.sp)
                        Text(status, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 22.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RiedButton(onClick = { attempt++ }, text = "New code", modifier = Modifier.focusRequester(focus))
                    RiedButton(onClick = onClose, text = "Close")
                }
            }
        }
    }
    LaunchedEffect(signedIn) { delay(50); runCatching { focus.requestFocus() } }
}
