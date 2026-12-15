package no.ried.riedtv.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.compose.foundation.layout.Row
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFocus

/** Rounded glass pill used for the top-bar chips (search, settings, aurora). */
@Composable
fun GlassChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    borderColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.rememberedFocus().height(64.dp).defaultMinSize(minWidth = 64.dp),
        shape = ClickableSurfaceDefaults.shape(RiedFocus.Shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = tint ?: RiedColors.Glass,
            focusedContainerColor = Color.White.copy(alpha = 0.18f),
            contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, borderColor ?: RiedColors.Glass2), shape = RiedFocus.Shape),
            focusedBorder = RiedFocus.border(),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Row(Modifier.height(64.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}
