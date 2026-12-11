package app.nudge

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

class MainActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_TAB = "tab"

        /** Bumped whenever something outside the app asks to show the notes list. */
        val notesRequests = kotlinx.coroutines.flow.MutableStateFlow(0)

        fun openNotes(context: Context) {
            context.startActivity(
                Intent(context, MainActivity::class.java).putExtra(EXTRA_TAB, "notes")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }

    private fun handle(intent: Intent?) {
        if (intent?.getStringExtra(EXTRA_TAB) == "notes") notesRequests.value++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val start = Themes.load(this)
        applyBars(start)
        super.onCreate(savedInstanceState)
        handle(intent)
        setContent {
            val palette by Themes.flow.collectAsState()
            LaunchedEffect(palette) { applyBars(palette) }
            CompositionLocalProvider(LocalPalette provides palette) {
                MaterialTheme(colorScheme = palette.scheme(), typography = appTypography()) {
                    Surface(Modifier.fillMaxSize(), color = Bg) { App() }
                }
            }
        }
    }

    private fun applyBars(p: Palette) {
        val t = android.graphics.Color.TRANSPARENT
        val style = if (p.dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        enableEdgeToEdge(style, style)
        window.setBackgroundDrawable(ColorDrawable(p.bg))
    }

    override fun onResume() {
        super.onResume()
        Watch.start(this)
        Delivery.deliverDue(this)
    }
}



@Composable
fun App() {
    val context = LocalContext.current
    val reminders by ReminderStore.flow(context).collectAsState()
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val notesRequest by MainActivity.notesRequests.collectAsState()
    LaunchedEffect(notesRequest) {
        if (notesRequest > 0) {
            tab = 1
            editing = null
        }
    }

    editing?.let { r ->
        BackHandler { editing = null }
        Editor(r, isNew = reminders.none { it.id == r.id }, onDone = { editing = null })
        return
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Home, null) },
                    label = { Text("Home") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, null) },
                    label = { Text("My notes") },
                )
            }
        },
    ) { inner ->
        val pad = Modifier.fillMaxSize().padding(inner).padding(horizontal = 20.dp)
        if (tab == 0) HomeTab(pad, tick, reminders, onNew = { editing = Reminder() }, onNotes = { tab = 1 })
        else NotesTab(pad, reminders, onNew = { editing = Reminder() }, onEdit = { editing = it })
    }
}

@Composable
private fun NewNoteButton(onNew: () -> kotlin.Unit) = Button(
    onClick = onNew,
    modifier = Modifier.fillMaxWidth().height(56.dp),
    shape = RoundedCornerShape(16.dp),
) { Text("New note", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTab(modifier: Modifier, tick: Int, reminders: List<Reminder>, onNew: () -> kotlin.Unit, onNotes: () -> kotlin.Unit) {
    val context = LocalContext.current
    val active = reminders.count { !it.archived && !it.paused }
    var settings by remember { mutableStateOf(false) }
    val hero = rememberSaveable { Characters.IDS.random() }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Nudge", Modifier.weight(1f), fontFamily = Display, fontSize = 22.sp, letterSpacing = (-0.4).sp, color = Ink)
            ThemeButton { settings = true }
        }
        Spacer(Modifier.height(36.dp))
        Spirit(hero, 190.dp)
        Spacer(Modifier.height(12.dp))
        Text(
            "Notes that find you.", fontFamily = Display, fontSize = 34.sp, lineHeight = 40.sp,
            letterSpacing = (-1).sp, color = Ink, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        NewNoteButton(onNew)
        Spacer(Modifier.height(12.dp))
        if (active > 0) OutlinedButton(
            onClick = onNotes, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) { Text("$active note${if (active == 1) "" else "s"} waiting", color = Ink) }
        key(tick) { Setup() }
        TextButton(onClick = {
            val ok = Delivery.tryNow(context)
            android.widget.Toast.makeText(
                context,
                if (ok) "Go to your home screen. A note appears in 5 seconds." else "Allow \"Pop up over other apps\" first.",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }) { Text("Try a pop-up", color = Muted) }
    }
    if (settings) ModalBottomSheet(onDismissRequest = { settings = false }, containerColor = MaterialTheme.colorScheme.surface) {
        SettingsSheet()
    }
}

/** A round swatch of the theme colours; opens the colour and pop-up settings. */
@Composable
private fun ThemeButton(onClick: () -> kotlin.Unit) {
    val ring = MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Change colour", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp).border(1.dp, ring, CircleShape)) {
            Themes.ALL.forEachIndexed { i, p ->
                drawArc(Color(p.accent), -90f + i * 90f, 90f, true, size = Size(size.width, size.height))
            }
        }
    }
}

@Composable
private fun Setup() {
    val context = LocalContext.current
    val overlay = Settings.canDrawOverlays(context)
    val usage = Watch.hasUsageAccess(context)
    if (overlay && usage) return
    Spacer(Modifier.height(12.dp))
    Card(colors = CardDefaults.cardColors(containerColor = CardBg), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Finish setup", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
            if (!overlay) PermRow("Pop up over other apps", "Allow") {
                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
            }
            if (!usage) PermRow("Wait for the home screen (Usage access)", "Allow") {
                val withPkg = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
                runCatching { context.startActivity(withPkg) }.onFailure { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            }
        }
    }
}

@Composable
private fun SettingsSheet() {
    val context = LocalContext.current
    val current = LocalPalette.current
    var lockScreen by remember { mutableStateOf(Options.lockScreen(context)) }
    val notif = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val fsi = Build.VERSION.SDK_INT < 34 ||
        context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Colour", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Themes.ALL.forEach { p ->
                val selected = p.id == current.id
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { Themes.set(context, p) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color(p.bg))
                            .border(if (selected) 2.5.dp else 1.dp, if (selected) Color(p.accent) else MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(p.accent)))
                    }
                    Text(p.label, fontSize = 13.sp, color = if (selected) Ink else Muted, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Show on the lock screen", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Ink)
                Text("Off: notes wait until you unlock", fontSize = 13.sp, color = Muted)
            }
            Switch(checked = lockScreen, onCheckedChange = { lockScreen = it; Options.setLockScreen(context, it) })
        }
        if (lockScreen && !notif) PermRow("Notifications", "Allow") {
            (context as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (lockScreen && !fsi && Build.VERSION.SDK_INT >= 34) PermRow("Full-screen notes", "Allow") {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")))
        }
        Text("Your notes stay on this phone. No account, no internet.", fontSize = 13.sp, color = Muted)
    }
}

@Composable
private fun PermRow(label: String, action: String, onClick: () -> kotlin.Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp, color = Ink)
        FilledTonalButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun NotesTab(modifier: Modifier, reminders: List<Reminder>, onNew: () -> kotlin.Unit, onEdit: (Reminder) -> kotlin.Unit) {
    val active = reminders.filter { !it.archived }
    val archived = reminders.filter { it.archived }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        item { Text("My notes", fontFamily = Display, fontSize = 28.sp, letterSpacing = (-0.6).sp, color = Ink) }
        item { NewNoteButton(onNew) }
        if (active.isEmpty()) item {
            Text("No active notes yet.", fontSize = 15.sp, color = Muted)
        }
        items(active, key = { it.id }) { r -> ReminderCard(r, onEdit = { onEdit(r) }) }
        if (archived.isNotEmpty()) item {
            TextButton(onClick = { showArchived = !showArchived }) {
                Text("${if (showArchived) "▾" else "▸"} Archived (${archived.size})", fontSize = 15.sp, color = Ink)
            }
        }
        if (showArchived) items(archived, key = { it.id }) { r -> ReminderCard(r, onEdit = { onEdit(r) }) }
    }
}

@Composable
private fun ReminderCard(r: Reminder, onEdit: () -> kotlin.Unit) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    val faded = r.paused || r.archived
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this note?") },
        text = { Text("\"${r.text}\" will be gone for good. Archive it instead to keep it without pop-ups.") },
        confirmButton = {
            TextButton(onClick = { confirmDelete = false; Actions.delete(context, r.id) }) { Text("Delete", color = Danger) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
    Card(colors = CardDefaults.cardColors(containerColor = CardBg), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Spirit(r.character, 48.dp, faint = faded)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (faded) Muted else Ink, lineHeight = 21.sp)
                    Text(
                        Schedule.describe(r),
                        fontSize = 13.sp, color = Muted,
                    )
                    Text(
                        when {
                            r.archived -> "Archived · ${Schedule.ago(r.lastShownAt)}"
                            r.paused -> "Paused · ${Schedule.ago(r.lastShownAt)}"
                            else -> "${Schedule.ago(r.lastShownAt)} · ${Schedule.until(r.nextDueAt)}"
                        },
                        fontSize = 13.sp, color = Muted,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEdit) { Text("Edit") }
                if (!r.archived) TextButton(onClick = { Actions.setPaused(context, r, !r.paused) }) { Text(if (r.paused) "Resume" else "Pause") }
                TextButton(onClick = { Actions.setArchived(context, r, !r.archived) }) { Text(if (r.archived) "Restore" else "Archive") }
                TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = Danger) }
            }
        }
    }
}

private data class Preset(val label: String, val times: Int, val every: Int, val unit: Period)

private val PRESETS = listOf(
    Preset("Once a day", 1, 1, Period.DAY),
    Preset("Twice a day", 2, 1, Period.DAY),
    Preset("Every 3 days", 1, 3, Period.DAY),
    Preset("Once a week", 1, 1, Period.WEEK),
    Preset("Once a month", 1, 1, Period.MONTH),
    Preset("Twice a year", 2, 1, Period.YEAR),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Editor(initial: Reminder, isNew: Boolean, onDone: () -> kotlin.Unit) {
    val context = LocalContext.current
    var r by remember { mutableStateOf(initial) }
    var quiet by remember { mutableStateOf(initial.quietStart != null) }
    var allDay by remember { mutableStateOf(initial.windowStart == initial.windowEnd) }

    fun pickTime(current: Int, set: (Int) -> kotlin.Unit) =
        TimePickerDialog(context, { _, h, m -> set(h * 60 + m) }, current / 60, current % 60, true).show()

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(if (isNew) "New note" else "Edit note", fontFamily = Display, fontSize = 28.sp, letterSpacing = (-0.6).sp, color = Ink)

        OutlinedTextField(
            value = r.text, onValueChange = { r = r.copy(text = it.take(280)) },
            label = { Text("What should it say?") },
            placeholder = { Text("A saying, a goal, or a self-care note") },
            textStyle = LocalTextStyle.current.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
        )

        Section("How often")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PRESETS.forEach { p ->
                FilterChip(
                    selected = r.times == p.times && r.every == p.every && r.unit == p.unit,
                    onClick = { r = r.copy(times = p.times, every = p.every, unit = p.unit) },
                    label = { Text(p.label) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stepper(r.times, 1..24) { r = r.copy(times = it) }
            Text(if (r.times == 1) " time every " else " times every ", fontSize = 15.sp)
            Stepper(r.every, 1..99) { r = r.copy(every = it) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach { u ->
                FilterChip(selected = r.unit == u, onClick = { r = r.copy(unit = u) },
                    label = { Text(if (r.every == 1) u.label else u.plural) })
            }
        }
        Text(Schedule.describe(r.copy(windowStart = 0, windowEnd = 0, quietStart = null)).substringBefore(" ·"), color = Muted)

        Section("Allowed hours")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Any time of day", Modifier.weight(1f))
            Switch(checked = allDay, onCheckedChange = { allDay = it })
        }
        if (!allDay) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeButton("From", r.windowStart, Modifier.weight(1f)) { pickTime(r.windowStart) { m -> r = r.copy(windowStart = m) } }
            TimeButton("To", r.windowEnd, Modifier.weight(1f)) { pickTime(r.windowEnd) { m -> r = r.copy(windowEnd = m) } }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Section("Quiet hours")
                Text("Never pop up during these hours", fontSize = 13.sp, color = Muted)
            }
            Switch(checked = quiet, onCheckedChange = { quiet = it })
        }
        if (quiet) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val qs = r.quietStart ?: 22 * 60
            val qe = r.quietEnd ?: 7 * 60
            TimeButton("From", qs, Modifier.weight(1f)) { pickTime(qs) { m -> r = r.copy(quietStart = m, quietEnd = qe) } }
            TimeButton("To", qe, Modifier.weight(1f)) { pickTime(qe) { m -> r = r.copy(quietStart = qs, quietEnd = m) } }
        }

        Section("Spirit animal")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("random") + Characters.IDS).forEach { id ->
                FilterChip(
                    selected = r.character == id, onClick = { r = r.copy(character = id) },
                    label = { Text(Characters.name(id)) },
                    leadingIcon = { Spirit(if (id == "random") "badger" else id, 26.dp, faint = id == "random") },
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onDone, Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
            Button(
                enabled = r.text.isNotBlank(),
                onClick = {
                    var out = r.copy(text = r.text.trim())
                    if (allDay) out = out.copy(windowStart = 0, windowEnd = 0)
                    out = if (quiet) out.copy(quietStart = out.quietStart ?: 22 * 60, quietEnd = out.quietEnd ?: 7 * 60)
                    else out.copy(quietStart = null, quietEnd = null)
                    Actions.save(context, out, scheduleChanged = isNew || scheduleKey(out) != scheduleKey(initial))
                    onDone()
                },
                modifier = Modifier.weight(1f).height(52.dp),
            ) { Text("Save", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

private fun scheduleKey(r: Reminder) = listOf(r.times, r.every, r.unit, r.windowStart, r.windowEnd, r.quietStart, r.quietEnd)

@Composable
private fun Section(title: String) = Text(title, fontSize = 15.sp, color = Ink, fontWeight = FontWeight.Bold)

@Composable
private fun Stepper(value: Int, range: IntRange, onChange: (Int) -> kotlin.Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.background(CardBg, RoundedCornerShape(12.dp)),
    ) {
        TextButton(onClick = { onChange((value - 1).coerceIn(range)) }) { Text("–", fontSize = 20.sp) }
        Text("$value", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
        TextButton(onClick = { onChange((value + 1).coerceIn(range)) }) { Text("+", fontSize = 20.sp) }
    }
}

@Composable
private fun TimeButton(label: String, minutes: Int, modifier: Modifier, onClick: () -> kotlin.Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(52.dp)) {
        Text("$label ${Schedule.hhmm(minutes)}", fontSize = 16.sp)
    }
}
