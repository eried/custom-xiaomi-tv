package no.ried.riedtv.ui.theme

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import no.ried.riedtv.ui.home.Logo

/**
 * Generic loading state: a softly pulsing "Loading…".
 * Reusable for anything (aurora page, app launches…); [message] replaces the text, e.g. for an error.
 */
@Composable
fun LoadingScreen(modifier: Modifier = Modifier, message: String? = null) {
    val glow by rememberInfiniteTransition(label = "loading").animateFloat(
        0.2f, 1.2f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "g")
    // Just the text, softly pulsing — no logo (reusable for any loading state).
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message ?: "Loading…", color = RiedColors.Dim.copy(alpha = if (message == null) 0.45f + 0.45f * (glow / 1.2f) else 1f),
            fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Medium, fontSize = 32.sp)
    }
}
