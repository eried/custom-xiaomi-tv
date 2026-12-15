package no.ried.riedtv.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import no.ried.riedtv.data.aurora.AuroraUi
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts
import androidx.compose.ui.text.font.FontWeight

fun AuroraUi.label(): String = "Aurora monitor: " + when (this) {
    AuroraUi.Quiet -> "Quiet"
    AuroraUi.Daylight -> "Daylight"
    AuroraUi.Offline -> "Offline"
    is AuroraUi.Active -> "ACTIVE · $intensity"
}

@Composable
fun AuroraChip(ui: AuroraUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val active = ui as? AuroraUi.Active
    GlassChip(
        onClick = onClick, modifier = modifier,
        tint = if (active != null) Color(0x99143C2D) else null,
        borderColor = if (active != null) RiedColors.Green.copy(alpha = 0.5f) else null,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 22.dp)) {
            if (active != null) {
                val blink by rememberInfiniteTransition(label = "dot").animateFloat(
                    1f, 0.4f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "blink")
                Box(Modifier.size(14.dp).alpha(blink).background(RiedColors.Green, CircleShape))
            } else {
                Box(Modifier.size(14.dp).background(Color(0xFF5B6870), CircleShape))
            }
            Text(ui.label(), color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 27.sp)
            if (active != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.height(26.dp)) {
                    listOf(active.green to RiedColors.Green, active.red to RiedColors.Red, active.violet to RiedColors.Violet).forEach { (v, c) ->
                        Box(Modifier.width(9.dp).height((v * 60).coerceIn(3f, 26f).dp)
                            .background(c, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp, bottomStart = 1.dp, bottomEnd = 1.dp)))
                    }
                }
            }
        }
    }
}
