package app.nudge

import android.app.TimePickerDialog
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File

private fun scheduleKey(r: Reminder) = listOf(r.mode, r.setTimes, r.times, r.every, r.unit, r.windowStart, r.windowEnd)

@Composable
private fun EditorBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun Gap() = Spacer(Modifier.height(6.dp))

@Composable
private fun CancelLink(onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            "Cancel", Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClose).padding(horizontal = 16.dp, vertical = 8.dp),
            fontFamily = Sans, fontSize = 14.sp, color = Muted,
        )
    }
}

@Composable
fun NoteEditor(initial: Reminder, isNew: Boolean, onClose: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    var r by remember { mutableStateOf(initial) }
    Sheet(onClose) {
        SheetTitle(if (isNew) "New note" else "Edit note", onClose)
        EditorBody {
            Caps("Title (optional)")
            Field(r.title, { r = r.copy(title = it.take(80)) }, "Leave it blank and the first line leads")
            Gap()
            Caps("Note")
            Field(r.text, { r = r.copy(text = it.take(400)) }, "What should pop up, and what you'll want to read in the moment.", minHeight = 110.dp, singleLine = false)
            Gap()
            WhenItPops(r) { r = it }
            Gap()
            Pill(
                if (isNew) "Set note" else "Save note",
                {
                    val out = r.copy(title = r.title.trim(), text = r.text.trim())
                    Actions.save(context, out, scheduleChanged = isNew || scheduleKey(out) != scheduleKey(initial))
                    onSaved(if (isNew) "Note set. It will find you." else "Note saved.")
                },
                Modifier.fillMaxWidth(), enabled = r.text.isNotBlank(),
            )
            CancelLink(onClose)
        }
    }
}

/** "When it pops": fixed daily times, or a number of surprise pops per period inside a window. */
@Composable
fun WhenItPops(r: Reminder, onChange: (Reminder) -> Unit) {
    val context = LocalContext.current
    fun pick(current: Int, set: (Int) -> Unit) =
        TimePickerDialog(context, { _, h, m -> set(h * 60 + m) }, current / 60, current % 60, false).show()

    Label("When it pops")
    Segmented(
        listOf(SegOption("At set times", Icons.Outlined.Schedule), SegOption("Do it randomly", Icons.Outlined.Shuffle)),
        if (r.mode == Mode.SET_TIMES) 0 else 1,
        { onChange(r.copy(mode = if (it == 0) Mode.SET_TIMES else Mode.RANDOM)) },
        height = 50.dp,
    )
    Gap()
    if (r.mode == Mode.SET_TIMES) {
        Caps("Pops every day at")
        r.setTimes.forEachIndexed { i, m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                TimeField(m, { pick(m) { v -> onChange(r.copy(setTimes = r.setTimes.toMutableList().also { it[i] = v }.distinct())) } }, Modifier.weight(1f))
                if (r.setTimes.size > 1) Box(
                    Modifier.padding(start = 8.dp).size(36.dp).clip(CircleShape).clickable(onClickLabel = "Remove time") {
                        onChange(r.copy(setTimes = r.setTimes.filterIndexed { j, _ -> j != i }))
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Close, "Remove time", Modifier.size(18.dp), tint = Muted) }
            }
        }
        if (r.setTimes.size < 8) Row(
            Modifier.clip(RoundedCornerShape(50)).clickable {
                val next = ((r.setTimes.maxOrNull() ?: (9 * 60)) + 4 * 60).coerceAtMost(23 * 60)
                pick(next) { v -> onChange(r.copy(setTimes = (r.setTimes + v).distinct())) }
            }.padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Add, null, Modifier.size(17.dp), tint = Ink)
            Text("Add another time", Modifier.padding(start = 6.dp), fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Ink)
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps("Pops each time", Modifier.weight(1f))
            StepperPill(r.times, 1..24) { onChange(r.copy(times = it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps("Repeats every", Modifier.weight(1f))
            StepperPill(r.every, 1..99) { onChange(r.copy(every = it)) }
        }
        Segmented(
            Period.entries.map { SegOption(it.label.replaceFirstChar(Char::uppercase)) },
            r.unit.ordinal, { onChange(r.copy(unit = Period.entries[it])) }, height = 42.dp,
        )
        Text(Schedule.summary(r), fontFamily = Sans, fontSize = 13.sp, color = Ink)
        Gap()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps("From")
                TimeField(r.windowStart, { pick(r.windowStart) { onChange(r.copy(windowStart = it)) } })
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps("Until")
                TimeField(r.windowEnd, { pick(r.windowEnd) { onChange(r.copy(windowEnd = it)) } })
            }
        }
        Text("Each pop lands at a surprise moment inside that window.", fontFamily = Sans, fontSize = 12.5.sp, color = Muted)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizEditor(initial: Reminder, isNew: Boolean, onClose: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var r by remember { mutableStateOf(initial) }
    val materials = remember { mutableStateListOf<Material>() }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val needsNew = r.questions.isEmpty() || materials.isNotEmpty() || r.text.trim() != initial.text.trim()
    val canGenerate = r.text.isNotBlank() || materials.isNotEmpty()
    val ai by LocalAi.state.collectAsState()
    LaunchedEffect(Unit) { LocalAi.refresh(context) }

    fun add(load: suspend () -> Material) {
        if (materials.size >= Quiz.MAX_ITEMS) return
        scope.launch {
            runCatching { load() }.onSuccess { if (materials.size < Quiz.MAX_ITEMS) materials += it }
                .onFailure { problem = it.message ?: "That file couldn't be read." }
        }
    }

    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) add { Quiz.load(context, uri).copy(name = "Photo ${materials.size + 1}") }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Quiz.MAX_ITEMS)) { uris ->
        uris.take(Quiz.MAX_ITEMS - materials.size).forEach { u -> add { Quiz.load(context, u) } }
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.take(Quiz.MAX_ITEMS - materials.size).forEach { u -> add { Quiz.load(context, u) } }
    }

    Sheet(onClose) {
        SheetTitle(if (isNew) "New pop quiz" else "Edit quiz", onClose)
        EditorBody {
            Caps("From photos or documents")
            Column(
                Modifier.fillMaxWidth().drawBehind {
                    drawRoundRect(
                        Faint, cornerRadius = CornerRadius(14.dp.toPx()),
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                    )
                }.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row {
                    Label("Study material", Modifier.weight(1f))
                    Text("${materials.size}/${Quiz.MAX_ITEMS}", fontFamily = Sans, fontSize = 12.5.sp, color = Muted)
                }
                Text("Pages, slides, a PDF, Word or text file. Up to 5 items.", fontFamily = Sans, fontSize = 12.sp, color = Muted)
                materials.forEachIndexed { i, m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (m.isText) Icons.AutoMirrored.Outlined.InsertDriveFile else Icons.Outlined.Image, null, Modifier.size(16.dp), tint = Ink)
                        Text(m.name, Modifier.weight(1f).padding(start = 8.dp), fontFamily = Sans, fontSize = 13.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.size(30.dp).clip(CircleShape).clickable { materials.removeAt(i) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Close, "Remove", Modifier.size(16.dp), tint = Muted)
                        }
                    }
                }
                val room = materials.size < Quiz.MAX_ITEMS && !busy
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Camera", {
                        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(dir, "shot-${System.currentTimeMillis()}.jpg"))
                        cameraUri = uri
                        camera.launch(uri)
                    }, Modifier.weight(1f), icon = Icons.Outlined.PhotoCamera, height = 38.dp, fontSize = 13.sp, enabled = room, pad = 6.dp)
                    Pill("Photos", { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        Modifier.weight(1f), icon = Icons.Outlined.Image, height = 38.dp, fontSize = 13.sp, enabled = room, pad = 6.dp)
                    Pill("Files", {
                        files.launch(arrayOf(
                            "application/pdf", "text/*", "image/*",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        ))
                    }, Modifier.weight(1f), icon = Icons.Outlined.Description, height = 38.dp, fontSize = 13.sp, enabled = room, pad = 6.dp)
                }
            }
            Gap()
            Caps("Or type what you're being tested on")
            Field(r.text, { r = r.copy(text = it.take(300)) }, "e.g. Photosynthesis, French verbs, SQL joins")
            Gap()
            Caps("Tag (optional)")
            Field(r.tag, { r = r.copy(tag = it.take(40)) }, "e.g. Quantum Physics")
            Gap()
            Slider(
                r.perPop.toFloat(), { r = r.copy(perPop = Math.round(it)) }, valueRange = 1f..5f,
                colors = SliderDefaults.colors(
                    thumbColor = Paper, activeTrackColor = Ink, inactiveTrackColor = Hairline,
                    
                ),
                thumb = { Box(Modifier.size(24.dp).clip(CircleShape).background(Paper).border(1.dp, Ink, CircleShape)) },
            )
            Text(
                if (r.perPop == 1) "1 question in each pop" else "${r.perPop} questions in each pop",
                fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Ink,
            )
            Gap()
            WhenItPops(r) { r = it }
            Gap()
            if (needsNew && ai !is LocalAi.State.Ready) { ModelCard(ai); Gap() }
            problem?.let { Text(it, fontFamily = Sans, fontSize = 13.sp, color = Ink, fontWeight = FontWeight.SemiBold) }
            if (!needsNew) Text("${r.questions.size} question${if (r.questions.size == 1) "" else "s"} ready.", fontFamily = Sans, fontSize = 13.sp, color = Muted)
            Pill(
                when {
                    busy -> "Writing on your phone…"
                    needsNew -> "Generate quiz"
                    else -> "Save quiz"
                },
                {
                    problem = null
                    if (!needsNew) {
                        Actions.save(context, r.copy(tag = r.tag.trim()), scheduleChanged = scheduleKey(r) != scheduleKey(initial))
                        onSaved("Quiz saved.")
                    } else {
                        busy = true
                        scope.launch {
                            runCatching {
                                Quiz.generate(context, r.text.trim(), r.tag.trim(), (r.perPop * 4).coerceIn(4, 8), materials.toList())
                            }.onSuccess { res ->
                                val out = r.copy(
                                    text = r.text.trim(), tag = r.tag.trim(), questions = res.questions, cursor = 0,
                                    title = if (r.tag.isBlank() && r.text.isBlank()) res.title else r.title,
                                )
                                Actions.save(context, out, scheduleChanged = isNew || scheduleKey(out) != scheduleKey(initial))
                                busy = false
                                onSaved("Quiz set. ${res.questions.size} question${if (res.questions.size == 1) "" else "s"} ready.")
                            }.onFailure {
                                busy = false
                                problem = it.message ?: "Something went wrong. Try again."
                            }
                        }
                    }
                },
                Modifier.fillMaxWidth(), icon = if (needsNew && !busy) Icons.Outlined.AutoAwesome else null,
                enabled = !busy && canGenerate && (!needsNew || ai is LocalAi.State.Ready),
            )
            if (busy) Text("Nothing leaves your phone. This can take a minute or two.", fontFamily = Sans, fontSize = 12.5.sp, color = Muted)
            CancelLink(onClose)
        }
    }
}

@Suppress("unused")
private fun decodeOk(bytes: ByteArray) = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) != null

/** Status and download control for the on-device quiz model. */
@Composable
fun ModelCard(ai: LocalAi.State) {
    val context = LocalContext.current
    val gb = { b: Long -> "%.1f".format(b / 1e9) }
    Column(
        Modifier.fillMaxWidth().border(1.dp, Ink, RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Label("Quiz maker")
        when (ai) {
            LocalAi.State.Ready -> {
                Body("The quiz maker is on this phone (${gb(LocalAi.SIZE)} GB). Quizzes are written offline.")
                Pill("Remove to free space", { LocalAi.remove(context) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Delete, height = 40.dp, fontSize = 13.sp)
            }
            is LocalAi.State.Downloading -> {
                val f = if (ai.total > 0) ai.done.toFloat() / ai.total else 0f
                LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth().height(4.dp), color = Ink, trackColor = Hairline, drawStopIndicator = {})
                Text("${(f * 100).toInt()}%  ·  ${gb(ai.done)} of ${gb(ai.total)} GB", fontFamily = Sans, fontSize = 12.5.sp, color = Muted)
                Body("You can leave this screen. Your notes work in the meantime.")
                Pill("Cancel download", { LocalAi.cancel(context) }, Modifier.fillMaxWidth(), height = 40.dp, fontSize = 13.sp)
            }
            else -> {
                Body("Quizzes are written on this phone by Qwen3, an open model. It's a one-time ${gb(LocalAi.SIZE)} GB download (Wi-Fi recommended); after that no internet is needed.")
                if (LocalAi.lowMemory(context)) Body("This phone has under 4 GB of memory, so making a quiz may be slow or fail.", color = Ink)
                if (ai is LocalAi.State.Failed) Text(ai.message, fontFamily = Sans, fontSize = 13.sp, color = Ink, fontWeight = FontWeight.SemiBold)
                Pill("Download (${gb(LocalAi.SIZE)} GB)", { LocalAi.download(context) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Download, height = 40.dp, fontSize = 13.sp, filled = true)
            }
        }
    }
}
