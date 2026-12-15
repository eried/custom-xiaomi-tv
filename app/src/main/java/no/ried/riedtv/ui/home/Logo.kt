package no.ried.riedtv.ui.home

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.tv.material3.Text
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts

/**
 * RIEDTV wordmark: wide heavy Orbitron, "RIED" solid off-white, "TV" aurora gradient with glow.
 * [tvAlpha]/[riedAlpha]/[glow] are driven by the boot intro; defaults are the resting state.
 */
@Composable
fun Logo(
    size: TextUnit,
    modifier: Modifier = Modifier,
    riedAlpha: Float = 1f,
    tvAlpha: Float = 1f,
    glow: Float = 1f,
    origin: TransformOrigin = TransformOrigin(0f, 0.5f),
) {
    val base = TextStyle(fontFamily = RiedFonts.Display, fontWeight = FontWeight.Black, fontSize = size, letterSpacing = 0.06.em)
    Row(
        modifier.graphicsLayer { scaleX = 1.18f; transformOrigin = origin },
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            "RIED",
            style = base.copy(color = RiedColors.Ink.copy(alpha = 0.8f), shadow = Shadow(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 10f)),
            modifier = Modifier.graphicsLayer { alpha = riedAlpha },
        )
        Text(
            "TV",
            style = base.copy(
                brush = RiedColors.TvGradient,
                shadow = Shadow(RiedColors.Green.copy(alpha = 0.35f + 0.6f * glow.coerceIn(0f, 1.5f) / 1.5f), Offset.Zero, 14f + 40f * glow),
            ),
            modifier = Modifier.graphicsLayer { alpha = tvAlpha },
        )
    }
}
