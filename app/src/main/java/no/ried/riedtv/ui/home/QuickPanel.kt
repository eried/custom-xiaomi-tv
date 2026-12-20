package no.ried.riedtv.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.size
import no.ried.riedtv.ui.theme.focusGlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.ried.riedtv.data.apps.AppEntry
import no.ried.riedtv.data.apps.CpuLoad
import no.ried.riedtv.data.apps.CpuSample
import no.ried.riedtv.data.apps.TaskManager
import no.ried.riedtv.data.hdmi.InputChoice
import no.ried.riedtv.data.hdmi.InputSwitch
import no.ried.riedtv.ui.settings.PanelFrame
import no.ried.riedtv.ui.settings.PanelTile
import no.ried.riedtv.ui.settings.SettingsTile
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts

private data class Running(val app: AppEntry, val mb: Long)

private const val GRAPH_POINTS = 60
private const val INPUTS_MS = 2_000L

/**
 * Left at the left edge of home, or Back held in any app: the settings pane's twin, sliding in from the left. TV inputs (every HDMI device that
 * answers right now), a live CPU / memory graph, and the running apps as a switcher: Up/Down walk the app names (OK
 * opens one), Right reaches Close (really stops it) and Info. Needs RIEDTV's debug connection to the box (AdbShell).
 */
@Composable
fun QuickPanel(onClose: () -> Unit, onSwitched: () -> Unit = {}) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as no.ried.riedtv.RiedApp
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val first = remember { FocusRequester() }
    val system = remember { FocusRequester() }
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    var inputs by remember { mutableStateOf<List<InputChoice>?>(null) }
    var inputFocus by remember { mutableStateOf(-1) } // which input has the focus, -1 = none
    var running by remember { mutableStateOf<List<Running>?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var blocked by remember { mutableStateOf(false) }
    val cpu = remember { mutableStateListOf<Float>() }
    val ram = remember { mutableStateListOf<Float>() }
    var ramText by remember { mutableStateOf("") }
    var memTotal by remember { mutableStateOf(0L) }
    var memAvail by remember { mutableStateOf(0L) }

    suspend fun loadApps() {
        val ps = app.shell.run(TaskManager.LIST) ?: run { running = emptyList(); return }
        running = withContext(Dispatchers.IO) {
            TaskManager.parse(ps, app.apps.installed(), app.packageName).map { Running(app.apps.entry(it.pkg), it.kb / 1024) }
        }
    }
    LaunchedEffect(Unit) {
        val dump = app.shell.run(InputSwitch.DUMP)
        if (dump == null) { blocked = true; inputs = emptyList(); running = emptyList(); return@LaunchedEffect }
        val s = InputSwitch.parse(dump)
        inputs = InputSwitch.inputs(s, InputSwitch.boxName(dump, s), InputSwitch.boxPort(dump, s))
        loadApps()
        // Devices come and go (after a wake the box needs some seconds to find them again): look again while open.
        while (true) {
            delay(INPUTS_MS)
            val d = app.shell.run(InputSwitch.DUMP) ?: continue
            val st = InputSwitch.parse(d)
            val fresh = InputSwitch.inputs(st, InputSwitch.boxName(d, st), InputSwitch.boxPort(d, st))
            if (inputFocus >= fresh.size) runCatching { first.requestFocus() } // the focused one is leaving
            inputs = fresh
        }
    }
    // The graph: one reading a second while the panel is open (CPU through the shell, memory from Android).
    LaunchedEffect(Unit) {
        val am = app.getSystemService(android.app.ActivityManager::class.java)
        var last: CpuSample? = null
        while (true) {
            val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            memTotal = mi.totalMem; memAvail = mi.availMem
            val used = (mi.totalMem - mi.availMem).toFloat() / mi.totalMem
            ram += used; if (ram.size > GRAPH_POINTS) ram.removeAt(0)
            ramText = "%.1f of %.1f GB".format((mi.totalMem - mi.availMem) / 1e9, mi.totalMem / 1e9)
            val now = app.shell.run(CpuLoad.READ)?.let(CpuLoad::parse)
            val p = if (last != null && now != null) CpuLoad.percent(last!!, now) else null
            if (now != null) last = now
            if (p != null) { cpu += p / 100f; if (cpu.size > GRAPH_POINTS) cpu.removeAt(0) }
            delay(1000)
        }
    }
    LaunchedEffect(inputs != null) { if (inputs != null) { delay(60); runCatching { first.requestFocus() } } }

    PanelFrame(slideIn = true, fromStart = true, modifier = Modifier.onKeyEvent { e ->
        // Right with nothing further right closes the panel, like Left closes Settings.
        // moveFocus already took the step: consume the key, or Android moves a second time (name → Info, skipping ✕).
        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) { if (!focus.moveFocus(FocusDirection.Right)) onClose(); true } else false
    }) {
        Heading("TV inputs")
        val ins = inputs
        when {
            ins == null -> Dim("Asking the HDMI cable…")
            blocked -> Dim("Allow RIEDTV's debugging on the TV (tick Always allow), then open this again")
            else -> ins.forEachIndexed { i, input ->
                val detail = listOfNotNull(input.port?.let { "HDMI $it" }, "showing now".takeIf { input.showing }).joinToString(" · ")
                // The same note over the screen as the remote's TV-input button, shown before the switch.
                PanelTile(SettingsTile(input.name, detail, wide = true) {
                    // The panel is on the box's own picture: picking the box is already done.
                    if (i == 0 && input.showing) onClose() else scope.launch {
                        // The remote button's pill (sending, one retry, done); without the service, just the switch.
                        val svc = no.ried.riedtv.service.KeyRemapService.instance
                        if (svc != null) svc.sendInput(input.name, input.command)
                        else InputSwitch.switchAndConfirm(app.shell::run, input.command,
                            now = { InputSwitch.pressTime(System.currentTimeMillis()) }, wait = { delay(InputSwitch.CHECK_MS) })
                        onSwitched()
                    }
                },
                    Modifier.fillMaxWidth().height(96.dp).onFocusChanged { if (it.hasFocus) inputFocus = i else if (inputFocus == i) inputFocus = -1 }
                        .then(if (i == 0) Modifier.focusRequester(first) else Modifier))
            }
        }

        Heading("System monitor")
        // OK on the graph opens Android's Apps screen (every app, its storage, memory and permissions).
        LoadGraph(cpu, ram, ramText, Modifier.focusRequester(system), onOpen = {
            runCatching { app.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            onClose()
        })

        Heading("Running apps")
        val rs = running
        when {
            rs == null -> EmptyTile("Looking…")
            rs.isEmpty() -> EmptyTile(if (blocked) "Needs RIEDTV's debugging allowed" else "Nothing else is running")
            else -> {
                val pkgs = rs.map { it.app.pkg }
                val names = pkgs.map { pkg -> reqs.getOrPut(pkg) { FocusRequester() } }
                MemoryBar(rs, memTotal, memAvail)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rs.forEachIndexed { i, r ->
                        androidx.compose.runtime.key(r.app.pkg) {
                        AppRow(r, appColor(i), memTotal, names, i,
                            onOpen = { app.apps.launch(r.app.pkg); onClose() },
                            onInfo = { app.apps.openInfo(r.app.pkg); onClose() },
                            onKill = {
                                scope.launch {
                                    val cmd = TaskManager.closeCommand(r.app.pkg) ?: return@launch
                                    // Move focus first (the app above, else below, else System), then drop the row,
                                    // so focus never falls out of the panel.
                                    val next = TaskManager.focusAfterClose(pkgs, r.app.pkg)
                                    runCatching { (next?.let { reqs[it] } ?: system).requestFocus() }
                                    running = running?.filter { it.app.pkg != r.app.pkg }
                                    if (app.shell.run(cmd) == null) note = "Couldn't reach the box's debugging"
                                    loadApps() // an app that started again by itself comes back here
                                }
                            })
                        }
                    }
                }
            }
        }
        note?.let { Text(it, color = RiedColors.Green, fontFamily = RiedFonts.Ui, fontSize = 22.sp) }
    }
}

private val AppColors = listOf(RiedColors.Teal, RiedColors.Violet, RiedColors.Green,
    androidx.compose.ui.graphics.Color(0xFFFFB347), androidx.compose.ui.graphics.Color(0xFFFF7AB6), androidx.compose.ui.graphics.Color(0xFF6AA8FF))
private fun appColor(i: Int) = AppColors[i % AppColors.size]

/** The box's whole memory in one bar: each running app in its colour, then everything else in use (system), then free. */
@Composable
private fun MemoryBar(rs: List<Running>, total: Long, avail: Long) {
    if (total <= 0) return
    val totalMb = total / 1_048_576f
    val appsMb = rs.sumOf { it.mb }.toFloat()
    val usedMb = (total - avail) / 1_048_576f
    val systemMb = (usedMb - appsMb).coerceAtLeast(0f)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).background(androidx.compose.ui.graphics.Color(0xFF141B22), RoundedCornerShape(7.dp))
            .border(1.dp, RiedColors.Glass2, RoundedCornerShape(7.dp)).padding(1.dp)) {
            rs.forEachIndexed { i, r -> if (r.mb > 0) Box(Modifier.weight(r.mb / totalMb).fillMaxSize().background(appColor(i))) }
            if (systemMb > 0) Box(Modifier.weight(systemMb / totalMb).fillMaxSize().background(RiedColors.Dim.copy(alpha = 0.45f)))
            val free = (1f - (appsMb + systemMb) / totalMb).coerceAtLeast(0.001f)
            Box(Modifier.weight(free).fillMaxSize())
        }
        Text("Apps %.1f GB  ·  system %.1f GB  ·  free %.1f GB".format(appsMb / 1024, systemMb / 1024, avail / 1_073_741_824f),
            color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 19.sp)
    }
}

/**
 * One running app as a single tile: its name and memory (a bar on the same scale as the box's memory, in the app's
 * colour from [MemoryBar]); ✕ (close) and ⓘ (info) inside on the right. Right goes name → ✕ → ⓘ; Up/Down always move
 * between the app names.
 */
@Composable
private fun AppRow(r: Running, color: androidx.compose.ui.graphics.Color, total: Long, names: List<FocusRequester>, i: Int,
                   onOpen: () -> Unit, onKill: () -> Unit, onInfo: () -> Unit) {
    val kill = remember { FocusRequester() }
    val info = remember { FocusRequester() }
    val walk = Modifier.focusProperties {
        names.getOrNull(i - 1)?.let { up = it }
        names.getOrNull(i + 1)?.let { down = it }
    }
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().height(96.dp).background(androidx.compose.ui.graphics.Color(0xFF141B22), shape).border(1.dp, RiedColors.Glass2, shape)
        .padding(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        var focused by remember { mutableStateOf(false) }
        androidx.tv.material3.Surface(
            onClick = onOpen,
            modifier = Modifier.weight(1f).fillMaxSize().focusRequester(names[i]).then(walk).focusProperties { right = kill }
                .focusGlow(focused).onFocusChanged { focused = it.isFocused },
            shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent,
                focusedContainerColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f), contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink),
            border = androidx.tv.material3.ClickableSurfaceDefaults.border(focusedBorder = no.ried.riedtv.ui.theme.RiedFocus.border(RoundedCornerShape(12.dp))),
            scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                    Text(r.app.label, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Text("  ${r.mb} MB", color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 20.sp)
                }
                val share = if (total > 0) (r.mb * 1_048_576f / total).coerceIn(0.01f, 1f) else 0f
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(8.dp).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f), RoundedCornerShape(4.dp))) {
                    Box(Modifier.fillMaxWidth(share).fillMaxSize().background(color, RoundedCornerShape(4.dp)))
                }
            }
        }
        IconTile(no.ried.riedtv.R.drawable.ic_close, "Close ${r.app.label}", onKill,
            Modifier.focusRequester(kill).then(walk).focusProperties { left = names[i]; right = info })
        IconTile(no.ried.riedtv.R.drawable.ic_info, "About ${r.app.label}", onInfo,
            Modifier.focusRequester(info).then(walk).focusProperties { left = kill })
    }
}

@Composable
private fun IconTile(@androidx.annotation.DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier.size(84.dp).focusGlow(focused, corner = 12.dp).onFocusChanged { focused = it.isFocused },
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent,
            focusedContainerColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f), contentColor = RiedColors.Dim, focusedContentColor = RiedColors.Ink),
        border = androidx.tv.material3.ClickableSurfaceDefaults.border(focusedBorder = no.ried.riedtv.ui.theme.RiedFocus.border(RoundedCornerShape(12.dp))),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.tv.material3.Icon(androidx.compose.ui.res.painterResource(icon), label, modifier = Modifier.size(34.dp))
        }
    }
}

/** CPU (teal) and memory (violet) over the last minute, 0–100 %, with the latest values. */
@Composable
private fun LoadGraph(cpu: List<Float>, ram: List<Float>, ramText: String, modifier: Modifier, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    var focused by remember { mutableStateOf(false) }
    androidx.tv.material3.Surface(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth().height(150.dp).focusGlow(focused).onFocusChanged { focused = it.isFocused },
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(containerColor = androidx.compose.ui.graphics.Color(0xFF141B22),
            focusedContainerColor = androidx.compose.ui.graphics.Color(0xFF1C252E), contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink),
        border = androidx.tv.material3.ClickableSurfaceDefaults.border(border = androidx.tv.material3.Border(BorderStroke(1.dp, RiedColors.Glass2), shape = shape),
            focusedBorder = no.ried.riedtv.ui.theme.RiedFocus.border(shape)),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text("CPU " + (cpu.lastOrNull()?.let { "${(it * 100).toInt()} %" } ?: "…"), color = RiedColors.Teal,
                fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 23.sp)
            Text("Memory " + ramText.ifBlank { "…" }, color = RiedColors.Violet, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 23.sp)
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(top = 10.dp)) {
            val stroke = Stroke(width = 3.dp.toPx())
            for (y in listOf(0f, 0.5f, 1f)) drawLine(RiedColors.Glass2, Offset(0f, size.height * y), Offset(size.width, size.height * y))
            for ((values, color) in listOf(ram to RiedColors.Violet, cpu to RiedColors.Teal)) {
                if (values.size < 2) continue
                val dx = size.width / (GRAPH_POINTS - 1)
                val x0 = size.width - dx * (values.size - 1) // newest on the right
                val path = Path()
                values.forEachIndexed { i, v ->
                    val p = Offset(x0 + dx * i, size.height * (1 - v.coerceIn(0f, 1f)))
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, color, style = stroke)
            }
        }
    }
    }
}

@Composable
private fun Heading(t: String) =
    Text(t.uppercase(), color = RiedColors.Dim, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 3.sp,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp))

/** The running-apps list with nothing in it: the same tile shape as an app row, so the section keeps its place. */
@Composable
private fun EmptyTile(t: String) {
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxWidth().height(96.dp).background(androidx.compose.ui.graphics.Color(0xFF141B22), shape).border(1.dp, RiedColors.Glass2, shape)
        .padding(horizontal = 22.dp), contentAlignment = androidx.compose.ui.Alignment.CenterStart) { Dim(t) }
}

@Composable
private fun Dim(t: String) = Text(t, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 22.sp)
