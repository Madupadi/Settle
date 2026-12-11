package app.nudge

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver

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
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        handle(intent)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Crimson, onPrimary = Ivory, secondary = Gold, onSecondary = Night,
                    background = Night, onBackground = Ivory, surface = Velvet, onSurface = Ivory,
                    surfaceVariant = Color(0xFF2A1218), onSurfaceVariant = Mist, outline = Color(0xFF7A2A38),
                    secondaryContainer = Color(0xFF4A1220), onSecondaryContainer = Ivory,
                    surfaceContainerHigh = Velvet, surfaceContainerHighest = Color(0xFF2A1218),
                ),
                typography = Typography().let { t ->
                    t.copy(
                        bodyLarge = t.bodyLarge.copy(fontFamily = Body, fontSize = 18.sp),
                        bodyMedium = t.bodyMedium.copy(fontFamily = Body, fontSize = 16.sp),
                        bodySmall = t.bodySmall.copy(fontFamily = Body, fontSize = 14.sp),
                        labelLarge = t.labelLarge.copy(fontFamily = Body, fontSize = 16.sp),
                        titleLarge = t.titleLarge.copy(fontFamily = Display),
                        headlineSmall = t.headlineSmall.copy(fontFamily = Display),
                    )
                },
            ) {
                Surface(Modifier.fillMaxSize(), color = Night) {
                    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x55B0122E), Color.Transparent), center = Offset(540f, 0f), radius = 1400f))) {
                        App()
                    }
                }
            }
        }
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
            NavigationBar(containerColor = Velvet) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Spirit("lion", 30.dp) },
                    label = { Text("Home", fontFamily = Body, fontSize = 15.sp) },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Spirit("elephant", 30.dp) },
                    label = { Text("My notes", fontFamily = Body, fontSize = 15.sp) },
                )
            }
        },
    ) { inner ->
        val pad = Modifier.fillMaxSize().padding(inner).padding(horizontal = 18.dp)
        if (tab == 0) HomeTab(pad, tick, reminders, onNew = { editing = Reminder() }, onNotes = { tab = 1 })
        else NotesTab(pad, reminders, onNew = { editing = Reminder() }, onEdit = { editing = it })
    }
}

@Composable
private fun NewNoteButton(onNew: () -> kotlin.Unit) = Button(
    onClick = onNew,
    modifier = Modifier.fillMaxWidth().height(56.dp),
    shape = RoundedCornerShape(16.dp),
) { Text("+ New note", fontFamily = Display, fontSize = 17.sp) }

@Composable
private fun HomeTab(modifier: Modifier, tick: Int, reminders: List<Reminder>, onNew: () -> kotlin.Unit, onNotes: () -> kotlin.Unit) {
    val context = LocalContext.current
    val active = reminders.count { !it.archived }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Header()
        key(tick) { Permissions() }
        OutlinedButton(
            onClick = {
                val ok = Delivery.tryNow(context)
                android.widget.Toast.makeText(
                    context,
                    if (ok) "Go to your home screen — a spirit appears in 5 seconds." else "Allow \"Pop up over your home screen\" first.",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
        ) { Text("Try it now", fontFamily = Display, fontSize = 17.sp, color = Ivory) }
        NewNoteButton(onNew)
        TextButton(onClick = onNotes, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (active == 0) "No notes yet. Add one, set how often, and close the app." else "You have $active note${if (active == 1) "" else "s"} waiting to surprise you →",
                fontFamily = Body, fontSize = 17.sp, color = Mist,
            )
        }
        Text(
            "Your notes live only on this phone. No account, no internet.",
            fontSize = 13.sp, color = Mist, modifier = Modifier.fillMaxWidth(),
        )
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
        item { Text("My notes", fontFamily = Display, fontSize = 30.sp, color = Gold) }
        item { NewNoteButton(onNew) }
        if (active.isEmpty()) item {
            Text("No active notes. Add one and your spirit will find you.", fontFamily = Body, fontSize = 17.sp, color = Mist)
        }
        items(active, key = { it.id }) { r -> ReminderCard(r, onEdit = { onEdit(r) }) }
        if (archived.isNotEmpty()) item {
            TextButton(onClick = { showArchived = !showArchived }) {
                Text("${if (showArchived) "▾" else "▸"} Archived (${archived.size})", fontFamily = Body, fontSize = 19.sp, color = Ivory)
            }
        }
        if (showArchived) items(archived, key = { it.id }) { r -> ReminderCard(r, onEdit = { onEdit(r) }) }
    }
}

@Composable
private fun Header() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spirit("badger", 76.dp)
            Spacer(Modifier.width(6.dp))
            Text("Nudge", fontFamily = Display, fontSize = 40.sp, color = Gold)
        }
        Text(
            "Notes that find you. Set how often, close the app, and a spirit animal made of red light brings your note at a random moment.",
            fontFamily = Body, fontSize = 18.sp, color = Ivory, lineHeight = 21.sp,
        )
    }
}

@Composable
private fun Permissions() {
    val context = LocalContext.current
    var lockScreen by remember { mutableStateOf(Options.lockScreen(context)) }
    val overlay = Settings.canDrawOverlays(context)
    val usage = Watch.hasUsageAccess(context)
    val notif = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val fsi = Build.VERSION.SDK_INT < 34 ||
        context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
    Card(colors = CardDefaults.cardColors(containerColor = Velvet), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (overlay && usage) "Where notes pop up" else "Let Nudge find you", fontFamily = Display, fontSize = 16.sp, color = Ivory)
            if (!overlay) PermRow("Pop up over your home screen", "Allow") {
                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
            }
            if (!usage) PermRow("Wait for the home screen (Usage access). Without it, notes may pop up over other apps", "Allow") {
                val withPkg = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
                runCatching { context.startActivity(withPkg) }.onFailure { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            }
            Text(
                "Home screen: after you unlock, and when you close an app" + if (overlay && usage) " ✓" else "",
                fontSize = 15.sp, color = Ivory,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Also on the lock screen", Modifier.weight(1f), fontSize = 15.sp, color = Ivory)
                Switch(checked = lockScreen, onCheckedChange = { lockScreen = it; Options.setLockScreen(context, it) })
            }
            if (!notif && (lockScreen || !overlay)) PermRow("Notifications", "Allow") {
                (context as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
            if (lockScreen && !fsi && Build.VERSION.SDK_INT >= 34) PermRow("Full-screen notes on the lock screen", "Allow") {
                context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")))
            }
        }
    }
}

@Composable
private fun PermRow(label: String, action: String, onClick: () -> kotlin.Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp, color = Ivory)
        FilledTonalButton(onClick = onClick) { Text(action) }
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
            TextButton(onClick = { confirmDelete = false; Actions.delete(context, r.id) }) { Text("Delete", color = Ember) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
    Card(colors = CardDefaults.cardColors(containerColor = Velvet), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Spirit(r.character, 48.dp, faint = faded)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.text, fontFamily = Body, fontSize = 19.sp, color = if (faded) Mist else Ivory, lineHeight = 21.sp)
                    Text(
                        "${Characters.name(r.character)} · ${Schedule.describe(r)}",
                        fontSize = 13.sp, color = Mist,
                    )
                    Text(
                        when {
                            r.archived -> "Archived · ${Schedule.ago(r.lastShownAt)}"
                            r.paused -> "Paused · ${Schedule.ago(r.lastShownAt)}"
                            else -> "${Schedule.ago(r.lastShownAt)} · ${Schedule.until(r.nextDueAt)}"
                        },
                        fontSize = 13.sp, color = Mist,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEdit) { Text("Edit") }
                if (!r.archived) TextButton(onClick = { Actions.setPaused(context, r, !r.paused) }) { Text(if (r.paused) "Resume" else "Pause") }
                TextButton(onClick = { Actions.setArchived(context, r, !r.archived) }) { Text(if (r.archived) "Restore" else "Archive") }
                TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = Ember) }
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
        Text(if (isNew) "New note" else "Edit note", fontFamily = Display, fontSize = 28.sp, color = Gold)

        OutlinedTextField(
            value = r.text, onValueChange = { r = r.copy(text = it.take(280)) },
            label = { Text("What should it say?") },
            placeholder = { Text("A saying, a goal, or a self-care note") },
            textStyle = LocalTextStyle.current.copy(fontFamily = Display, fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
        )

        Section("Who delivers it")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("random") + Characters.IDS).forEach { id ->
                FilterChip(
                    selected = r.character == id, onClick = { r = r.copy(character = id) },
                    label = { Text(Characters.name(id)) },
                    leadingIcon = { Spirit(if (id == "random") "badger" else id, 26.dp, faint = id == "random") },
                )
            }
        }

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
        Text(Schedule.describe(r.copy(windowStart = 0, windowEnd = 0, quietStart = null)).substringBefore(" ·"), color = Mist)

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
                Text("Never pop up during these hours", fontSize = 13.sp, color = Mist)
            }
            Switch(checked = quiet, onCheckedChange = { quiet = it })
        }
        if (quiet) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val qs = r.quietStart ?: 22 * 60
            val qe = r.quietEnd ?: 7 * 60
            TimeButton("From", qs, Modifier.weight(1f)) { pickTime(qs) { m -> r = r.copy(quietStart = m, quietEnd = qe) } }
            TimeButton("To", qe, Modifier.weight(1f)) { pickTime(qe) { m -> r = r.copy(quietStart = qs, quietEnd = m) } }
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
            ) { Text("Save", fontFamily = Display, fontSize = 16.sp) }
        }
    }
}

private fun scheduleKey(r: Reminder) = listOf(r.times, r.every, r.unit, r.windowStart, r.windowEnd, r.quietStart, r.quietEnd)

@Composable
private fun Section(title: String) = Text(title, fontFamily = Display, fontSize = 16.sp, color = Gold, fontWeight = FontWeight.Normal)

@Composable
private fun Stepper(value: Int, range: IntRange, onChange: (Int) -> kotlin.Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.background(Velvet, RoundedCornerShape(12.dp)),
    ) {
        TextButton(onClick = { onChange((value - 1).coerceIn(range)) }) { Text("–", fontSize = 20.sp) }
        Text("$value", fontFamily = Display, fontSize = 17.sp, color = Ivory)
        TextButton(onClick = { onChange((value + 1).coerceIn(range)) }) { Text("+", fontSize = 20.sp) }
    }
}

@Composable
private fun TimeButton(label: String, minutes: Int, modifier: Modifier, onClick: () -> kotlin.Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(52.dp)) {
        Text("$label ${Schedule.hhmm(minutes)}", fontFamily = Body, fontSize = 19.sp)
    }
}
