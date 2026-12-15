package no.ried.riedtv.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import no.ried.riedtv.ui.home.rememberedFocus
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

/**
 * The one button shape used everywhere: glass rounded rectangle (same corners as app tiles),
 * aurora focus ring, icon and/or label centred.
 */
@Composable
fun RiedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    height: Dp = 64.dp,
    fontSize: TextUnit = 27.sp,
    display: Boolean = false,
    container: Color = RiedColors.Glass,
    borderColor: Color = RiedColors.Glass2,
    onLongClick: (() -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Surface(
        onClick = onClick, onLongClick = onLongClick,
        modifier = modifier.focusGlow(focused).rememberedFocus().onFocusChanged { focused = it.isFocused }.height(height).defaultMinSize(minWidth = height),
        shape = ClickableSurfaceDefaults.shape(RiedFocus.Shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container, focusedContainerColor = Color.White.copy(alpha = 0.18f),
            contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, borderColor), shape = RiedFocus.Shape),
            focusedBorder = RiedFocus.border(),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Row(
            // Icon-only buttons are exact squares so the icon sits dead centre.
            if (text == null) Modifier.size(height) else Modifier.fillMaxHeight().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            if (icon != null) Icon(painterResource(icon), contentDescription = text, modifier = Modifier.size(height * 0.45f))
            if (text != null) Text(
                text, fontFamily = if (display) RiedFonts.Display else RiedFonts.Ui,
                fontWeight = if (display) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = fontSize, letterSpacing = if (display) 2.sp else 0.sp,
            )
            content?.invoke()
        }
    }
}
