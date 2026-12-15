@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package no.ried.riedtv.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import no.ried.riedtv.data.apps.AppEntry
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts
import no.ried.riedtv.ui.theme.RiedFocus
import no.ried.riedtv.ui.theme.focusGlow

private val TileShape = RoundedCornerShape(16.dp)

@Composable
fun AppTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    width: Int = 262, height: Int = 147, // six tiles + "+" fit the row without scrolling
    highlight: Color? = null,
    content: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick, onLongClick = onLongClick,
        modifier = modifier.focusGlow(focused).rememberedFocus().onFocusChanged { focused = it.isFocused }.size(width.dp, height.dp),
        shape = ClickableSurfaceDefaults.shape(TileShape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF111111), focusedContainerColor = Color(0xFF111111)),
        border = ClickableSurfaceDefaults.border(
            border = if (highlight != null) Border(BorderStroke(3.dp, highlight), inset = (-3).dp, shape = TileShape) else Border.None,
            focusedBorder = if (highlight != null) Border(BorderStroke(4.dp, highlight), inset = (-4).dp, shape = TileShape) else RiedFocus.border(TileShape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f),
    ) { content() }
}

@Composable
fun AppBanner(app: AppEntry) {
    if (app.pkg == no.ried.riedtv.data.apps.MACHINE_ID) { MachineBanner(); return }
    if (app.banner != null) {
        AsyncImage(app.banner, app.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (app.icon != null) AsyncImage(app.icon, null, modifier = Modifier.size(64.dp))
            Text(app.label, color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, maxLines = 1)
        }
    }
}

/**
 * Banner of the built-in Movie Roulette (chosen in the picks page: "E · Cinema marquee"): an old theatre sign, warm
 * bulbs around the edge that chase slowly, and the name in glowing marquee letters.
 */
@Composable
fun MachineBanner() {
    val chase by androidx.compose.animation.core.rememberInfiniteTransition(label = "bulbs").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(9000, // slow: a bulb step every 3 s, calm in the corner of the eye
            easing = androidx.compose.animation.core.LinearEasing)), label = "chase")
    Box(Modifier.fillMaxSize().background(Color(0xFF150B04))) { // the sign fills the whole tile, like the app banners
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val r = 10.dp.toPx()
            drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF2B1808), Color(0xFF150B04))),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))

            // Bulbs every ~16 dp along the inside edge; every third one dims in turn → a slow chase.
            val step = 17.dp.toPx(); val inset = 17.dp.toPx(); val dot = 2.4.dp.toPx() // further in, smaller
            val pts = mutableListOf<androidx.compose.ui.geometry.Offset>()
            var x = inset; while (x <= size.width - inset) { pts += androidx.compose.ui.geometry.Offset(x, inset); x += step }
            var y = inset + step; while (y <= size.height - inset) { pts += androidx.compose.ui.geometry.Offset(size.width - inset, y); y += step }
            x = size.width - inset - step; while (x >= inset) { pts += androidx.compose.ui.geometry.Offset(x, size.height - inset); x -= step }
            y = size.height - inset - step; while (y > inset) { pts += androidx.compose.ui.geometry.Offset(inset, y); y -= step }
            val phase = (chase * 3).toInt()
            pts.forEachIndexed { i, p ->
                val lit = i % 3 != phase
                // Fainter bulbs: a soft frame, not a bright border.
                drawCircle(Color(0xFFFFB347).copy(alpha = if (lit) 0.16f else 0.05f), radius = dot * 2.2f, center = p)
                drawCircle((if (lit) Color(0xFFFFE39A) else Color(0xFF8A6A30)).copy(alpha = if (lit) 0.6f else 0.35f), radius = dot, center = p)
            }
        }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val glow = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xFFFF9A3C), blurRadius = 18f))
            Text("MOVIE", color = Color(0xFFFFE8B0), fontFamily = RiedFonts.Display, fontWeight = FontWeight.Black, fontSize = 25.sp,
                lineHeight = 27.sp, letterSpacing = 2.sp, style = glow)
            Text("ROULETTE", color = Color(0xFFFFE8B0), fontFamily = RiedFonts.Display, fontWeight = FontWeight.Black, fontSize = 25.sp,
                lineHeight = 27.sp, letterSpacing = 2.sp, style = glow)
            Text("TONIGHT", color = Color(0xFFFFCF7A), fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                letterSpacing = 5.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Half-height tile (same width/corners as an app tile) that stays faded until focused: Add / Arrange. */
@Composable
fun FadedPill(text: String, @androidx.annotation.DrawableRes icon: Int, onClick: () -> Unit, active: Boolean = false, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.height(70.dp).width(270.dp).onFocusChanged { focused = it.isFocused }
            .alpha(if (focused || active) 1f else 0.5f),
        shape = ClickableSurfaceDefaults.shape(TileShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (active) RiedColors.Green.copy(alpha = 0.25f) else RiedColors.Glass,
            focusedContainerColor = Color.White.copy(alpha = 0.18f), contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink,
        ),
        border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(1.dp, RiedColors.Glass2), shape = TileShape), focusedBorder = RiedFocus.border(TileShape)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            androidx.tv.material3.Icon(androidx.compose.ui.res.painterResource(icon), null, modifier = Modifier.size(30.dp))
            Text(text, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/**
 * Which remote button opens this app from anywhere (Settings › Remote buttons): a small remote drawn in outline and
 * the button's name, on a glass pill at the bottom of the tile.
 */
@Composable
fun KeyBadge(key: String, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Color(0xD9060B0F), RoundedCornerShape(50)).border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
            .padding(start = 10.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(10.dp, 20.dp)) { // the remote: an outlined bar with one button
            val w = 1.6.dp.toPx()
            drawRoundRect(RiedColors.Ink, style = androidx.compose.ui.graphics.drawscope.Stroke(w),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width / 2))
            drawCircle(RiedColors.Teal, radius = 2.dp.toPx(), center = androidx.compose.ui.geometry.Offset(size.width / 2, size.height * 0.32f))
        }
        Text(key, color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1)
    }
}

/** Pinned apps + a thin "+" tile. Long-press (hold OK) on an app opens its menu: move, remove, close, info. */
@Composable
fun AppsRow(
    apps: List<AppEntry>,
    badges: Map<String, String> = emptyMap(),
    badgesShown: Boolean = true,
    onLaunch: (AppEntry) -> Unit,
    onEdit: (AppEntry) -> Unit,
    onAdd: () -> Unit,
    onRightEdge: () -> Unit,
    firstFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            "APPS",
            color = RiedColors.Dim, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold,
            fontSize = 24.sp, letterSpacing = 4.sp, modifier = Modifier.padding(start = 26.dp, bottom = 4.dp),
        )
        // Apps scroll in the row; "+" sits outside it, pinned to the right edge (lined up with the column above).
        Row(Modifier.fillMaxWidth().padding(end = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            // No focusRestorer: coming down from above lands on the app geometrically below, not the last one used.
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(start = 24.dp, end = 0.dp, top = 12.dp, bottom = 12.dp),
        ) {
            itemsIndexed(apps, key = { _, a -> a.pkg }) { i, app ->
                // The badge hangs over the tile's top-right corner, outside it (the tile clips its own content).
                Box {
                    AppTile(
                        onClick = { onLaunch(app) },
                        onLongClick = { onEdit(app) },
                        modifier = if (i == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    ) { AppBanner(app) }
                    badges[app.pkg]?.let {
                        val a by androidx.compose.animation.core.animateFloatAsState(if (badgesShown) 1f else 0f,
                            androidx.compose.animation.core.tween(if (badgesShown) 300 else 900), label = "badge")
                        // zIndex: a focused tile is lifted above its neighbours; the badge must stay on top of it.
                        KeyBadge(it, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-14).dp).zIndex(2f).alpha(a))
                    }
                }
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.width(20.dp))
        run {
                // Tall, thin "+" tile: faded until focused. Moving/removing apps lives in the long-press menu.
                var focused by remember { mutableStateOf(false) }
                Surface(
                    onClick = onAdd,
                    modifier = Modifier.focusGlow(focused).rememberedFocus().size(96.dp, 147.dp).onFocusChanged { focused = it.isFocused }.alpha(if (focused) 1f else 0.5f)
                        .onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) { if (e.nativeKeyEvent.repeatCount == 0) onRightEdge(); true } else false }
                        .then(if (apps.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(TileShape),
                    colors = ClickableSurfaceDefaults.colors(containerColor = RiedColors.Glass, focusedContainerColor = Color.White.copy(alpha = 0.18f),
                        contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink),
                    border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(1.dp, RiedColors.Glass2), shape = TileShape), focusedBorder = RiedFocus.border(TileShape)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f),
                ) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        androidx.tv.material3.Icon(androidx.compose.ui.res.painterResource(no.ried.riedtv.R.drawable.ic_add), "Add app", modifier = Modifier.size(40.dp))
                    }
                }
        }
        }
    }
}
