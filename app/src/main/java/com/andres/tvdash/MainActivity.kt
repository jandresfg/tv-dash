package com.andres.tvdash

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.Canvas
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val device = Device(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) { Dashboard(device) }
        }
    }
}

@Composable
fun Dashboard(device: Device) {
    val scope = rememberCoroutineScope()
    var shell by remember { mutableStateOf(Shell.state()) }
    var ram by remember { mutableStateOf(device.ram()) }
    var storage by remember { mutableStateOf(device.storage()) }
    var cpu by remember { mutableStateOf<Float?>(null) }
    var temp by remember { mutableStateOf<Float?>(null) }
    var tweaks by remember { mutableStateOf<Tweaks?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val firstButton = remember { FocusRequester() }
    var pending by remember { mutableStateOf<Pending?>(null) }
    var breakdown by remember { mutableStateOf<Breakdown?>(null) }

    // Refresh status every 2 seconds.
    LaunchedEffect(Unit) {
        while (true) {
            withContext(Dispatchers.IO) {
                shell = Shell.state()
                ram = device.ram()
                storage = device.storage()
                if (shell == Shell.State.READY) {
                    cpu = runCatching { device.cpu() }.getOrNull() ?: cpu
                    temp = runCatching { device.temperature() }.getOrNull()
                    if (tweaks == null) tweaks = runCatching { device.tweaks() }.getOrNull()
                }
            }
            delay(2000)
        }
    }
    // Focus the first action once Shizuku is ready; disabled buttons can't take focus.
    LaunchedEffect(shell) { if (shell == Shell.State.READY) { delay(100); runCatching { firstButton.requestFocus() } } }

    fun act(label: String, action: () -> String) {
        if (busy != null) return
        busy = label
        message = "$label…"
        scope.launch {
            message = withContext(Dispatchers.IO) {
                runCatching(action).getOrElse { "$label failed: ${it.message}" }
            }
            tweaks = withContext(Dispatchers.IO) { runCatching { device.tweaks() }.getOrNull() }
            busy = null
        }
    }

    /** Shows the confirmation popup; the action runs only after "go ahead". */
    fun ask(explanation: Explanation, label: String, returnFocus: FocusRequester, action: () -> String) {
        pending = Pending(explanation, returnFocus) { act(label, action) }
    }

    val ready = shell == Shell.State.READY
    val focus = remember { List(9) { FocusRequester() } }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0E141A)).padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("TV Dash", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)

        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            StatCard("RAM", AnnotatedString("${gb(ram.used)} / ${gb(ram.total)}"), ram.fraction, Modifier.weight(1f).fillMaxHeight().focusRequester(focus[7]), enabled = ready) {
                message = "Reading memory use…"
                scope.launch {
                    val rows = withContext(Dispatchers.IO) { runCatching { device.ramByProcess() }.getOrDefault(emptyList()) }
                    message = ""
                    breakdown = Breakdown("RAM by process", "Memory each process uses (PSS), largest first.", rows, device.ram().used, device.ram().total, "Kernel, drivers & file cache", focus[7])
                }
            }
            StatCard("Storage", AnnotatedString("${gb(storage.used)} / ${gb(storage.total)}"), storage.fraction, Modifier.weight(1f).fillMaxHeight().focusRequester(focus[8]), enabled = ready) {
                message = "Reading storage use…"
                scope.launch {
                    val rows = withContext(Dispatchers.IO) { runCatching { device.storageByApp() }.getOrDefault(emptyList()) }
                    message = ""
                    breakdown = Breakdown("Storage by app", "App code plus data (data includes cache), largest first.", rows, device.storage().used, device.storage().total, "System & other files", focus[8])
                }
            }
            CpuCard(ready, cpu, temp, Modifier.weight(1f).fillMaxHeight())
        }

        if (!ready) ShizukuBanner(shell)

        Text("Actions", color = Color.Gray, fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ActionButton("Free memory", ready, Modifier.focusRequester(firstButton).focusRequester(focus[0])) {
                ask(Explanations.freeMemory, "Freeing memory", focus[0], device::freeMemory)
            }
            ActionButton("Stop all apps", ready, Modifier.focusRequester(focus[1])) {
                scope.launch {
                    val apps = withContext(Dispatchers.IO) { device.stopCandidates().map(device::label).sorted() }
                    ask(Explanations.stopAllApps(apps), "Stopping apps", focus[1], device::stopAllApps)
                }
            }
            ActionButton("Clear caches", ready, Modifier.focusRequester(focus[2])) {
                ask(Explanations.clearCaches, "Clearing caches", focus[2], device::clearCaches)
            }
            ActionButton("Optimize apps", ready, Modifier.focusRequester(focus[3])) {
                ask(Explanations.optimizeApps, "Optimizing apps (about a minute)", focus[3], device::optimizeApps)
            }
        }

        tweaks?.let { t ->
            Text("Settings", color = Color.Gray, fontSize = 18.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ActionButton("Screensaver: ${onOff(t.screensaverOn)}", true, Modifier.focusRequester(focus[4])) {
                    ask(Explanations.screensaver(!t.screensaverOn), "Screensaver", focus[4]) {
                        device.setScreensaver(!t.screensaverOn); "Screensaver ${onOff(!t.screensaverOn)}"
                    }
                }
                ActionButton("Location: ${onOff(t.locationOn)}", true, Modifier.focusRequester(focus[5])) {
                    ask(Explanations.location(!t.locationOn), "Location", focus[5]) {
                        device.setLocation(!t.locationOn); "Location ${onOff(!t.locationOn)}"
                    }
                }
                ActionButton("Animations: ${onOff(t.animationsOn)}", true, Modifier.focusRequester(focus[6])) {
                    ask(Explanations.animations(!t.animationsOn), "Animations", focus[6]) {
                        device.setAnimations(!t.animationsOn); "Animations ${onOff(!t.animationsOn)}"
                    }
                }
            }
        }

        Text(message, color = Color(0xFFA5D6A7), fontSize = 20.sp)
    }

    pending?.let { p ->
        fun close(run: Boolean) {
            pending = null
            if (run) p.run()
            scope.launch { delay(100); runCatching { p.returnFocus.requestFocus() } }
        }
        ConfirmDialog(p.explanation, onGoAhead = { close(true) }, onBack = { close(false) })
    }

    breakdown?.let { b ->
        BreakdownDialog(b) {
            breakdown = null
            scope.launch { delay(100); runCatching { b.returnFocus.requestFocus() } }
        }
    }
}

/** [total] is the device's used RAM or storage; rows are shown as a share of it. */
class Breakdown(
    val title: String,
    val subtitle: String,
    val rows: List<Entry>,
    val total: Long,
    /** Device capacity (total RAM or storage), so the chart can show free space too. */
    val capacity: Long,
    val unattributedLabel: String,
    val returnFocus: FocusRequester,
)

/** Colors for the largest entries; the rest share [OtherColor]. */
private val SegmentColors = listOf(
    Color(0xFF64B5F6), Color(0xFF81C784), Color(0xFFFFB74D), Color(0xFFBA68C8),
    Color(0xFF4DD0E1), Color(0xFFF06292), Color(0xFFDCE775), Color(0xFFA1887F),
)
private val OtherColor = Color(0xFF78909C)
private val UnattributedColor = Color(0xFF37474F)

private fun percent(bytes: Long, total: Long): String {
    val p = if (total <= 0) 0.0 else bytes * 100.0 / total
    return if (p < 1) "<1%" else "${p.toInt()}%"
}

@Composable
fun BreakdownDialog(b: Breakdown, onClose: () -> Unit) {
    val first = remember { FocusRequester() }
    val colored = b.rows.take(SegmentColors.size)
    val otherBytes = b.rows.drop(SegmentColors.size).sumOf { it.bytes }
    // Used memory or storage that no listed process/app accounts for (kernel, system files, file cache).
    val unattributed = (b.total - b.rows.sumOf { it.bytes }).coerceAtLeast(0)
    val free = (b.capacity - b.total).coerceAtLeast(0)
    val segments = colored.mapIndexed { i, e -> e.bytes to SegmentColors[i] } +
        listOf(otherBytes to OtherColor, unattributed to UnattributedColor, free to Color.Transparent)
    val chartTotal = segments.sumOf { it.first }.coerceAtLeast(1)

    LaunchedEffect(b) { delay(100); runCatching { first.requestFocus() } }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(Modifier.fillMaxWidth(0.7f).fillMaxHeight(0.9f), colors = CardDefaults.cardColors(containerColor = Color(0xFF1A232C))) {
            Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(b.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("${b.subtitle} Percentages are of the ${gb(b.total)} in use. Press Back to close.", color = Color.Gray, fontSize = 16.sp)

                // Stacked chart of everything in use.
                // Free space is the empty, outlined part at the end.
                Row(
                    Modifier.fillMaxWidth().height(22.dp)
                        .border(1.dp, Color.Gray, RoundedCornerShape(6.dp))
                        .clip(RoundedCornerShape(6.dp)),
                ) {
                    segments.filter { it.first > 0 }.forEach { (bytes, color) ->
                        Box(Modifier.weight(bytes.toFloat() / chartTotal).fillMaxHeight().background(color))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Legend(OtherColor, "Other ${if (b.rows.size > SegmentColors.size) "(${b.rows.size - SegmentColors.size} more)" else ""} · ${percent(otherBytes, b.total)}")
                    Legend(UnattributedColor, "${b.unattributedLabel} · ${percent(unattributed, b.total)}")
                    Legend(Color.Transparent, "Free · ${gb(free)} of ${gb(b.capacity)}", outlined = true)
                }

                if (b.rows.isEmpty()) Text("Couldn't read the list.", color = Color.White, fontSize = 18.sp)
                androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(b.rows.size) { i ->
                        val row = b.rows[i]
                        val interaction = remember { MutableInteractionSource() }
                        val focused by interaction.collectIsFocusedAsState()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                                .focusable(interactionSource = interaction)
                                .background(if (focused) Color(0xFF2C3844) else Color.Transparent, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(14.dp).background(SegmentColors.getOrElse(i) { OtherColor }, RoundedCornerShape(3.dp)))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(row.name, color = Color.White, fontSize = 17.sp, maxLines = 1)
                                if (row.detail.isNotEmpty()) Text(row.detail, color = Color.Gray, fontSize = 13.sp, maxLines = 1)
                            }
                            Text(mb(row.bytes), color = Color.Gray, fontSize = 16.sp)
                            Spacer(Modifier.width(16.dp))
                            Text(
                                percent(row.bytes, b.total),
                                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(56.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, outlined: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(12.dp).background(color, RoundedCornerShape(3.dp))
                .then(if (outlined) Modifier.border(1.dp, Color.Gray, RoundedCornerShape(3.dp)) else Modifier),
        )
        Spacer(Modifier.width(8.dp))
        Text(label, color = Color.Gray, fontSize = 14.sp)
    }
}

class Pending(val explanation: Explanation, val returnFocus: FocusRequester, val run: () -> Unit)

@Composable
fun ConfirmDialog(e: Explanation, onGoAhead: () -> Unit, onBack: () -> Unit) {
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(e) { delay(100); runCatching { backFocus.requestFocus() } }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onBack,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            Modifier.fillMaxWidth(0.7f),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A232C)),
        ) {
            Column(Modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(e.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("What it does", color = Color.Gray, fontSize = 16.sp)
                Text(e.what, color = Color.White, fontSize = 17.sp, lineHeight = 24.sp)
                Text("Effect on performance", color = Color.Gray, fontSize = 16.sp)
                Text(e.performance, color = Color.White, fontSize = 17.sp, lineHeight = 24.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ActionButton("Go back", true, Modifier.focusRequester(backFocus), onBack)
                    ActionButton(e.goAhead, true, onClick = onGoAhead)
                }
            }
        }
    }
}

private val Green = Color(0xFF81C784)
private val Orange = Color(0xFFFFB74D)
private val Red = Color(0xFFE57373)

/** Load: green below 65%, orange to 85%, red above. */
private fun loadColor(fraction: Float) = when {
    fraction > 0.85f -> Red
    fraction > 0.65f -> Orange
    else -> Green
}

/** Temperature: green below 60 °C, orange to 75 °C, red above. */
private fun tempColor(celsius: Float) = when {
    celsius >= 75f -> Red
    celsius >= 60f -> Orange
    else -> Green
}

/** Temperature gauge scale, in °C. */
private const val TEMP_MIN = 30f
private const val TEMP_MAX = 90f

@Composable
fun CpuCard(ready: Boolean, cpu: Float?, temp: Float?, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF1A232C))) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("CPU", color = Color.Gray, fontSize = 18.sp)
            if (!ready) {
                Spacer(Modifier.height(10.dp))
                Text("Needs Shizuku", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Gauge(
                        fraction = cpu ?: 0f,
                        value = cpu?.let { "${(it * 100).toInt()}%" } ?: "…",
                        label = "load",
                        color = loadColor(cpu ?: 0f),
                    )
                    Gauge(
                        fraction = temp?.let { (it - TEMP_MIN) / (TEMP_MAX - TEMP_MIN) } ?: 0f,
                        value = temp?.let { "${it.toInt()}°" } ?: "…",
                        label = "temp",
                        color = temp?.let(::tempColor) ?: Green,
                    )
                }
            }
        }
    }
}

/** A 240° arc gauge with the value in the middle and a label under it. */
@Composable
fun Gauge(fraction: Float, value: String, label: String, color: Color, size: androidx.compose.ui.unit.Dp = 84.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(Color(0xFF2C3844), 150f, 240f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color, 150f, 240f * fraction.coerceIn(0f, 1f), false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(value, color = color, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = Color.Gray, fontSize = 13.sp, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

private fun onOff(on: Boolean) = if (on) "on" else "off"

@Composable
fun StatCard(
    title: String,
    value: AnnotatedString,
    fraction: Float,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit = {},
) {
    val color = loadColor(fraction)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Card(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        interactionSource = interaction,
        border = if (focused) androidx.compose.foundation.BorderStroke(3.dp, Color.White) else null,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A232C), disabledContainerColor = Color(0xFF1A232C)),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Color.Gray, fontSize = 18.sp)
            Text(value, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = color,
                trackColor = Color(0xFF2C3844),
            )
        }
    }
}

@Composable
fun ActionButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.scale(if (focused) 1.1f else 1f),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) Color.White else Color(0xFF2C3844),
            contentColor = if (focused) Color.Black else Color.White,
        ),
    ) {
        Text(label, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
fun ShizukuBanner(state: Shell.State) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val buttonFocus = remember { FocusRequester() }
    // The action buttons are disabled, so give focus to the banner's button.
    LaunchedEffect(state) { delay(100); runCatching { buttonFocus.requestFocus() } }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF3E2723))) {
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            val onEthernet = remember(state) { isOnEthernet(context) }
            Text(
                when {
                    state == Shell.State.NOT_RUNNING && onEthernet -> "Shizuku isn't running, so actions are off. " +
                        "Unplug the Ethernet cable first: Shizuku starts through Wireless debugging, which only works " +
                        "on Wi-Fi. Then turn on Wireless debugging in Developer options and start Shizuku in its app. " +
                        "Plug the cable back in afterwards.$FROM_COMPUTER"
                    state == Shell.State.NOT_RUNNING -> "Shizuku isn't running, so actions are off. Turn on " +
                        "Wireless debugging in Developer options, then start Shizuku in its app.$FROM_COMPUTER"
                    else -> "TV Dash needs permission to use Shizuku."
                },
                color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f),
            )
            if (state == Shell.State.NO_PERMISSION) {
                ActionButton("Grant", true, Modifier.focusRequester(buttonFocus)) { Shizuku.requestPermission(1) }
            } else {
                // Step 1: turn on Wireless debugging. Step 2: start Shizuku.
                ActionButton("Developer options", true, Modifier.focusRequester(buttonFocus)) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
                ActionButton("Open Shizuku", true) {
                    val pm = context.packageManager
                    val intent = pm.getLeanbackLaunchIntentForPackage(SHIZUKU_PACKAGE)
                        ?: pm.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
                    if (intent != null) context.startActivity(intent)
                }
            }
        }
    }
}

/** True when the active network is Ethernet; Wireless debugging turns itself off then. */
private fun isOnEthernet(context: android.content.Context): Boolean {
    val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
}

/** The other way to start Shizuku, instead of the Shizuku app. */
private const val FROM_COMPUTER = "\n\nOr, instead of the Shizuku app: from a computer with adb on the same network, " +
    "run scripts/start-shizuku.sh from github.com/jandresfg/tv-dash. It also keeps adb reachable over Ethernet " +
    "until the next reboot."

private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
