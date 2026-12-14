package app.nudge

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val t = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.light(t, t), SystemBarStyle.light(t, t))
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = scheme, typography = appTypography()) {
                Surface(Modifier.fillMaxSize(), color = Paper) { App() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Watch.start(this)
        Delivery.deliverDue(this)
    }
}

private enum class Screen { HOME, SETTINGS, ARCHIVE }

private sealed interface Sheet {
    data object Chooser : Sheet
    data class Edit(val r: Reminder, val isNew: Boolean) : Sheet
}

private const val LAUNCHED = "launched"

/** Bumps on every resume so permission checks refresh after a trip to Settings. */
@Composable
private fun resumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    return tick
}

@Composable
fun App() {
    val context = LocalContext.current
    val prefs = remember { ReminderStore.prefs(context) }
    var launching by remember { mutableStateOf(!prefs.getBoolean(LAUNCHED, false)) }
    if (launching) {
        Launch(onDone = {
            prefs.edit().putBoolean(LAUNCHED, true).apply()
            launching = false
        })
        return
    }

    val reminders by ReminderStore.flow(context).collectAsState()
    var screen by remember { mutableStateOf(Screen.HOME) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var preview by remember { mutableStateOf<PopContent?>(null) }
    var deleting by remember { mutableStateOf<Reminder?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    val tick = resumeTick()

    BackHandler(screen != Screen.HOME) { screen = if (screen == Screen.ARCHIVE) Screen.SETTINGS else Screen.HOME }
    LaunchedEffect(toast) { if (toast != null) { delay(2600); toast = null } }

    val actions = CardActions(
        edit = { sheet = Sheet.Edit(it, false) },
        archive = { r ->
            Actions.setArchived(context, r, !r.archived)
            toast = if (r.archived) "Back on your notes." else "Archived. It's in Settings if you need it."
        },
        delete = { deleting = it },
        showNow = { r -> if (!Delivery.showNow(context, r)) preview = PopContent.of(r) },
    )

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Header(onHome = { screen = Screen.HOME }, onSettings = { screen = if (screen == Screen.HOME) Screen.SETTINGS else Screen.HOME })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (screen) {
                    Screen.HOME -> Home(reminders.filter { !it.archived }, tick, actions, onPreview = {
                        val next = reminders.filter { !it.archived && it.ready }.minByOrNull { it.nextDueAt ?: Long.MAX_VALUE }
                        preview = next?.let { PopContent.of(it) } ?: PopContent("", Lines.SAMPLES.random())
                    })
                    Screen.SETTINGS -> SettingsScreen(tick, onArchive = { screen = Screen.ARCHIVE })
                    Screen.ARCHIVE -> ArchiveScreen(reminders.filter { it.archived }, actions)
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pill(
                        "Review launch", { launching = true }, icon = Icons.Outlined.Replay,
                        height = 34.dp, dashed = true, caps = true,
                    )
                    Spacer(Modifier.weight(1f))
                    if (screen == Screen.HOME) CircleButton(Icons.Outlined.Add, "Add", { sheet = Sheet.Chooser }, size = 54.dp, iconSize = 26.dp)
                }
            }
        }
        toast?.let { Toast(it, Modifier.align(Alignment.BottomCenter)) }
    }

    when (val s = sheet) {
        Sheet.Chooser -> Chooser(onClose = { sheet = null }, onPick = { kind ->
            sheet = Sheet.Edit(
                if (kind == Kind.QUIZ) Reminder(kind = Kind.QUIZ, mode = Mode.RANDOM, times = 3, windowStart = 8 * 60, windowEnd = 22 * 60)
                else Reminder(),
                true,
            )
        })
        is Sheet.Edit -> if (s.r.isQuiz) QuizEditor(s.r, s.isNew, onClose = { sheet = null }, onSaved = { sheet = null; toast = it })
        else NoteEditor(s.r, s.isNew, onClose = { sheet = null }, onSaved = { sheet = null; toast = it })
        null -> {}
    }
    deleting?.let { r ->
        DeleteDialog(r, onKeep = { deleting = null }, onDelete = {
            Actions.delete(context, r.id)
            deleting = null
            toast = "Deleted."
        })
    }
    preview?.let { p ->
        BackHandler { preview = null }
        PopPreview(p, onClose = { preview = null })
    }
}

private class CardActions(
    val edit: (Reminder) -> Unit,
    val archive: (Reminder) -> Unit,
    val delete: (Reminder) -> Unit,
    val showNow: (Reminder) -> Unit,
)

private val pagePad = Modifier.fillMaxSize().padding(horizontal = 20.dp)
private val listPad = PaddingValues(top = 24.dp, bottom = 96.dp)

@Composable
private fun Home(items: List<Reminder>, tick: Int, actions: CardActions, onPreview: () -> Unit) {
    LazyColumn(pagePad, contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PageTitle("Coming up")
                Text(
                    buildAnnotatedString {
                        append("Quizzes test you. Notes remind you. ")
                        withStyle(SpanStyle(background = Ink, color = Paper)) { append("Everything lands in the order it will find you.") }
                    },
                    fontFamily = Sans, fontSize = 14.sp, lineHeight = 22.sp, color = Muted,
                )
            }
        }
        item { key(tick) { SetupCard() } }
        item { Pill("Preview a home pop", onPreview, Modifier.fillMaxWidth(), icon = Icons.Outlined.AutoAwesome) }
        if (items.isEmpty()) item {
            EmptyCard(Icons.Outlined.NotificationsNone, "Nothing coming up", "Tap + to add a note or a quiz. It will find you later.")
        }
        items(items.sortedBy { it.nextDueAt ?: Long.MAX_VALUE }, key = { it.id }) { ReminderCard(it, actions) }
    }
}

@Composable
private fun SettingsScreen(tick: Int, onArchive: () -> Unit) {
    Column(pagePad.verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageTitle("Settings")
        Spacer(Modifier.height(6.dp))
        Text("Archive", fontFamily = SerifTitle, fontSize = 16.sp, color = Ink)
        SettingsRow(Icons.Outlined.Inventory2, "Archived notes and quizzes", onArchive)
        Spacer(Modifier.height(8.dp))
        Text("Pop-ups", fontFamily = SerifTitle, fontSize = 16.sp, color = Ink)
        key(tick) { Permissions() }
        Spacer(Modifier.height(8.dp))
        Text("Quizzes", fontFamily = SerifTitle, fontSize = 16.sp, color = Ink)
        val context = LocalContext.current
        val ai by LocalAi.state.collectAsState()
        LaunchedEffect(Unit) { LocalAi.refresh(context) }
        ModelCard(ai)
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(50)).border(1.dp, Ink, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(19.dp), tint = Ink)
        Text(label, Modifier.weight(1f).padding(start = 12.dp), fontFamily = Sans, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontSize = 14.5.sp, color = Ink)
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = Ink)
    }
}

@Composable
private fun ArchiveScreen(items: List<Reminder>, actions: CardActions) {
    LazyColumn(pagePad, contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PageTitle("Archive")
                Body("Notes and quizzes that have stopped popping. Restore one and it starts finding you again.")
            }
        }
        if (items.isEmpty()) item {
            EmptyCard(Icons.Outlined.Inventory2, "The archive is empty", "Archive a note or a quiz when it has done its job.")
        }
        items(items, key = { it.id }) { ReminderCard(it, actions) }
    }
}

@Composable
private fun EmptyCard(icon: ImageVector, title: String, text: String) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, Ink, CardShape).padding(horizontal = 24.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(42.dp).border(1.dp, Ink, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), tint = Ink)
        }
        Text(title, Modifier.padding(top = 18.dp, bottom = 8.dp), fontFamily = SerifTitle, fontSize = 17.sp, color = Ink, textAlign = TextAlign.Center)
        Body(text, align = TextAlign.Center)
    }
}

@Composable
private fun ReminderCard(r: Reminder, actions: CardActions) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().border(1.dp, Ink, CardShape).padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (r.isQuiz) Tag("Quiz", Icons.Outlined.School) else Tag("Reminder", Icons.Outlined.Description)
            Spacer(Modifier.weight(1f))
            Box {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).clickable(onClickLabel = "More") { menu = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.MoreHoriz, "More", Modifier.size(20.dp), tint = Ink) }
                DropdownMenu(
                    menu, { menu = false },
                    shape = RoundedCornerShape(16.dp), containerColor = Paper,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Ink), shadowElevation = 6.dp,
                ) {
                    MenuRow(Icons.Outlined.Edit, if (r.isQuiz) "Edit quiz" else "Edit note") { menu = false; actions.edit(r) }
                    if (r.archived) MenuRow(Icons.Outlined.Replay, "Restore") { menu = false; actions.archive(r) }
                    else MenuRow(Icons.Outlined.Inventory2, "Archive") { menu = false; actions.archive(r) }
                    MenuRow(Icons.Outlined.Delete, "Delete") { menu = false; actions.delete(r) }
                }
            }
        }
        Text(
            r.heading, Modifier.padding(top = 12.dp, bottom = 12.dp, end = 4.dp),
            fontFamily = SerifTitle, fontSize = 17.sp, lineHeight = 23.sp, color = Ink, maxLines = 4,
        )
        HorizontalDivider(Modifier.padding(end = 4.dp), color = Ink, thickness = 1.dp)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).border(1.dp, Ink, CircleShape))
            Caps(
                if (r.archived) "Archived" else Schedule.describe(r) + if (r.isQuiz) " · ${r.questions.size} question" + if (r.questions.size == 1) "" else "s" else "",
                Modifier.weight(1f).padding(start = 8.dp, end = 8.dp), size = 10.5.sp,
            )
            if (!r.archived) Pill("Show now", { actions.showNow(r) }, height = 32.dp, fontSize = 12.5.sp)
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, fontFamily = Sans, fontSize = 15.sp, color = Ink) },
        leadingIcon = { Icon(icon, null, Modifier.size(19.dp), tint = Ink) },
        onClick = onClick,
        modifier = Modifier.widthIn(min = 170.dp),
    )
}

@Composable
private fun Toast(text: String, modifier: Modifier) {
    Row(
        modifier.systemBarsPadding().padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper)
            .border(1.dp, Ink, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CheckCircle, null, Modifier.size(20.dp), tint = Ink)
        Text(text, Modifier.padding(start = 12.dp), fontFamily = Sans, fontSize = 14.sp, color = Ink)
    }
}


/** A white panel over a dimmed screen. */
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(12.dp), contentAlignment = Alignment.Center) {
            Panel(content = content)
        }
    }
}

@Composable
fun SheetTitle(title: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp)) {
        Text(title, Modifier.align(Alignment.Center), fontFamily = SerifTitle, fontSize = 20.sp, color = Ink)
        Box(
            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(34.dp).clip(CircleShape).clickable(onClickLabel = "Close", onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Close, "Close", Modifier.size(20.dp), tint = Muted) }
    }
}

@Composable
private fun Chooser(onClose: () -> Unit, onPick: (Kind) -> Unit) {
    Sheet(onClose) {
        SheetTitle("What are you adding?", onClose)
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ChoiceCard(Icons.Outlined.School, "Quiz", "Questions that test what you know.") { onPick(Kind.QUIZ) }
            ChoiceCard(Icons.AutoMirrored.Outlined.InsertDriveFile, "Note", "A reminder that comes back to you.") { onPick(Kind.NOTE) }
        }
    }
}

@Composable
private fun ChoiceCard(icon: ImageVector, title: String, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CardShape).border(1.dp, Ink, CardShape).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp).padding(top = 1.dp), tint = Ink)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, fontFamily = SerifTitle, fontSize = 17.sp, color = Ink)
            Body(text, Modifier.padding(top = 4.dp), color = Ink)
        }
    }
}

@Composable
private fun DeleteDialog(r: Reminder, onKeep: () -> Unit, onDelete: () -> Unit) {
    Sheet(onKeep) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (r.isQuiz) "Delete this quiz?" else "Delete this note?", fontFamily = SerifTitle, fontSize = 19.sp, color = Ink)
            Body("\u201C${r.heading}\u201D will be gone for good. Archiving keeps it instead.", align = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Pill("Delete", onDelete, Modifier.fillMaxWidth(), height = 44.dp)
            Pill("Keep it", onKeep, Modifier.fillMaxWidth(), height = 44.dp)
        }
    }
}

private data class Perm(val title: String, val text: String, val granted: Boolean, val open: () -> Unit)

@Composable
private fun permissions(): List<Perm> {
    val context = LocalContext.current
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return buildList {
        add(Perm("Pop over other apps", "Lets a note land on your home screen.", Settings.canDrawOverlays(context)) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        })
        add(Perm("Wait for the home screen", "Usage access, so nothing pops up over the app you're in.", Watch.hasUsageAccess(context)) {
            val withPkg = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
            runCatching { context.startActivity(withPkg) }.onFailure { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        })
        if (Build.VERSION.SDK_INT >= 33) add(
            Perm(
                "Notifications", "Keeps nudge awake in the background.",
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            ) { notify.launch(Manifest.permission.POST_NOTIFICATIONS) },
        )
    }
}

@Composable
private fun Permissions() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { permissions().forEach { PermRow(it) } }
}

@Composable
private fun PermRow(p: Perm) {
    Row(
        Modifier.fillMaxWidth().border(1.dp, Ink, FieldShape).padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Label(p.title)
            Text(p.text, fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 17.sp, color = Muted)
        }
        Spacer(Modifier.width(10.dp))
        if (p.granted) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = Ink)
            Caps("On", Modifier.padding(start = 4.dp, end = 6.dp), color = Ink)
        } else Pill("Allow", p.open, height = 34.dp, fontSize = 12.5.sp)
    }
}

/** On the home screen only while something is missing. */
@Composable
private fun SetupCard() {
    val missing = permissions().filter { !it.granted }
    if (missing.isEmpty()) return
    Column(Modifier.fillMaxWidth().border(1.dp, Ink, CardShape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caps("Finish setup", color = Ink)
        missing.forEach { PermRow(it) }
    }
}

/** The first-run sequence (and "Review launch"): the logo, the idea, then the switches that make pop-ups work. */
@Composable
private fun Launch(onDone: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val tick = resumeTick()
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps("${step + 1} / 2")
            Spacer(Modifier.weight(1f))
            if (step == 1) Text(
                "Skip for now", Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDone).padding(8.dp),
                fontFamily = Sans, fontSize = 13.sp, color = Muted,
            )
        }
        if (step == 0) {
            val a = remember { Animatable(0f) }
            LaunchedEffect(Unit) { a.animateTo(1f, tween(900)) }
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.scale(0.6f + 0.4f * a.value).alpha(a.value)) { Logo(72.dp) }
                Text("nudge", Modifier.padding(top = 22.dp).alpha(a.value), fontFamily = SerifDisplay, fontSize = 52.sp, color = Ink)
                Text(
                    buildAnnotatedString { withStyle(SpanStyle(background = Ink, color = Paper)) { append(" Notes that find you. ") } },
                    Modifier.padding(top = 10.dp).alpha(a.value), fontFamily = Sans, fontSize = 16.sp, color = Ink,
                )
                Body(
                    "Write a note or build a quiz, pick when it pops, then close the app. It lands on your home screen when you least expect it.",
                    Modifier.padding(top = 22.dp).alpha(a.value), align = TextAlign.Center,
                )
            }
            Pill("Get started", { step = 1 }, Modifier.fillMaxWidth(), height = 50.dp)
        } else {
            Column(Modifier.weight(1f).padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PageTitle("Let it find you")
                Body("nudge needs a few switches to pop up on your home screen. Your notes stay on this phone.")
                Spacer(Modifier.height(4.dp))
                key(tick) { Permissions() }
            }
            Pill("Continue", onDone, Modifier.fillMaxWidth(), height = 50.dp)
        }
    }
}
