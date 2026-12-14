package app.nudge

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The on-device quiz writer: Qwen3 1.7B (Apache 2.0) run with Google AI Edge LiteRT-LM.
 * The model is downloaded once; after that quizzes are written with no internet.
 */
object LocalAi {
    private const val TAG = "NudgeAi"
    private const val FILE = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm"
    private const val URL =
        "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/3e71fdc616e563401dead2e0992fbf39c79390f6/$FILE"
    const val SIZE = 977_184_032L
    private val OLD_FILES = listOf("gemma-4-E2B-it.litertlm")
    private const val KEY_DOWNLOAD = "model_download"

    sealed interface State {
        data object Missing : State
        data class Downloading(val done: Long, val total: Long) : State
        data object Ready : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var poller: Job? = null
    private val busy = Mutex()

    private fun file(ctx: Context) = File(ctx.getExternalFilesDir("models") ?: File(ctx.filesDir, "models"), FILE)
    private fun dm(ctx: Context) = ctx.getSystemService(DownloadManager::class.java)
    private fun prefs(ctx: Context) = ReminderStore.prefs(ctx)

    /** Under about 4 GB of RAM the model may not load or may be very slow. */
    fun lowMemory(ctx: Context): Boolean {
        val info = ActivityManager.MemoryInfo()
        ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        return info.totalMem < 3_500_000_000L
    }

    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        OLD_FILES.forEach { File(file(app).parentFile, it).delete() }
        val id = prefs(app).getLong(KEY_DOWNLOAD, -1)
        if (id >= 0) { watch(app, id); return }
        _state.value = if (file(app).length() == SIZE) State.Ready else State.Missing
    }

    fun download(ctx: Context) {
        val app = ctx.applicationContext
        if (prefs(app).getLong(KEY_DOWNLOAD, -1) >= 0) return
        val f = file(app).also { it.parentFile?.mkdirs(); it.delete() }
        val req = DownloadManager.Request(Uri.parse(URL))
            .setTitle("nudge quiz maker")
            .setDescription("Qwen3, about 1 GB. Needed once.")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationUri(Uri.fromFile(f))
        val id = dm(app).enqueue(req)
        prefs(app).edit().putLong(KEY_DOWNLOAD, id).apply()
        _state.value = State.Downloading(0, SIZE)
        watch(app, id)
    }

    fun cancel(ctx: Context) {
        val app = ctx.applicationContext
        val id = prefs(app).getLong(KEY_DOWNLOAD, -1)
        if (id >= 0) dm(app).remove(id)
        prefs(app).edit().remove(KEY_DOWNLOAD).apply()
        poller?.cancel()
        file(app).delete()
        _state.value = State.Missing
    }

    fun remove(ctx: Context) = cancel(ctx)

    private fun watch(app: Context, id: Long) {
        if (poller?.isActive == true) return
        poller = scope.launch {
            while (isActive) {
                val c = dm(app).query(DownloadManager.Query().setFilterById(id))
                val row = c?.use {
                    if (!it.moveToFirst()) null
                    else Triple(
                        it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                        it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                        it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                    )
                }
                when {
                    row == null -> { finish(app, State.Missing); return@launch }
                    row.first == DownloadManager.STATUS_SUCCESSFUL -> {
                        finish(app, if (file(app).length() == SIZE) State.Ready else State.Failed("The download was incomplete. Try again."))
                        return@launch
                    }
                    row.first == DownloadManager.STATUS_FAILED -> {
                        dm(app).remove(id)
                        finish(app, State.Failed("The download failed. Check your connection and space (1 GB), then try again."))
                        return@launch
                    }
                    else -> _state.value = State.Downloading(row.second.coerceAtLeast(0), if (row.third > 0) row.third else SIZE)
                }
                delay(700)
            }
        }
    }

    private fun finish(app: Context, s: State) {
        prefs(app).edit().remove(KEY_DOWNLOAD).apply()
        if (s !is State.Ready) file(app).delete()
        _state.value = s
    }

    private var useGpu: Boolean? = null
    private val answerLine = Regex("^\\W*Answer\\W*[A-Da-d]\\b", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))

    /** GPU first, CPU as fallback; a backend that fails anywhere in the run is not tried again. */
    private fun run(ctx: Context, prompt: String, count: Int): String {
        var last: Throwable? = null
        for (gpu in useGpu?.let { listOf(it) } ?: listOf(true, false)) {
            var engine: Engine? = null
            try {
                engine = Engine(
                    EngineConfig(
                        modelPath = file(ctx).path,
                        backend = if (gpu) Backend.GPU() else Backend.CPU(),
                        maxNumTokens = 4096,
                        cacheDir = ctx.cacheDir.path,
                    ),
                ).also { it.initialize() }
                val out = engine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(
                            "You write short multiple-choice quizzes that test real understanding. " +
                                "Follow the requested format exactly and write nothing else.",
                        ),
                        samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7),
                        maxOutputToken = 110 * count + 60,
                    ),
                ).use { convo ->
                    fun ask(msg: String) = convo.sendMessage(Contents.of(Content.Text(msg)), extraContext = mapOf("enable_thinking" to false))
                        .contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                    var raw = ask(prompt)
                    repeat(2) {
                        val missing = count - answerLine.findAll(raw).count()
                        if (missing > 0) raw += "\n\n" + ask("Write $missing more different questions about the same material, in exactly the same format. No title.")
                    }
                    raw
                }
                Log.d(TAG, "gpu=$gpu reply=${out.take(1500)}")
                useGpu = gpu
                return out
            } catch (t: Throwable) {
                last = t
                Log.w(TAG, "gpu=$gpu failed", t)
                if (t is OutOfMemoryError) break
            } finally {
                runCatching { engine?.close() }
            }
        }
        error(
            if (last is OutOfMemoryError) "This phone ran out of memory making the quiz. Try less material."
            else "The quiz maker couldn't run on this phone.",
        )
    }

    /** Writes [count] multiple-choice questions from [topic] and the study material. */
    suspend fun quiz(ctx: Context, topic: String, tag: String, count: Int, text: String): QuizResult =
        withContext(Dispatchers.IO) {
            if (_state.value != State.Ready) error("Download the quiz maker first.")
            busy.withLock { parse(run(ctx.applicationContext, prompt(topic, tag, count, text), count), count) }
        }

    private fun prompt(topic: String, tag: String, count: Int, text: String) = buildString {
        val material = text.isNotBlank()
        append("Write exactly $count multiple-choice questions")
        if (material) append(" that test the study material")
        if (topic.isNotBlank()) append(if (material) ", focusing on: $topic" else " about: $topic")
        if (tag.isNotBlank()) append(" (subject: $tag)")
        append(". Each question is under 25 words with 4 short options and exactly one correct option.\n")
        append("Use exactly this format and nothing else:\n\n")
        append("Title: <quiz name, at most 5 words>\n\n")
        append("Q: <question>\nA) <option>\nB) <option>\nC) <option>\nD) <option>\nAnswer: <letter>\nWhy: <one short sentence>\n")
        if (text.isNotBlank()) append("\nStudy material:\n").append(text)
    }

    private val optionLine = Regex("""^\(?([A-Da-d])[).:]\s*(.+)$""")

    private fun parse(raw: String, count: Int): QuizResult {
        val lines = raw.replace("**", "").lines().map { it.trim() }.filter { it.isNotEmpty() }
        val title = lines.firstOrNull { it.startsWith("Title:", true) }?.substringAfter(':')?.trim()?.trim('<', '>', ' ').orEmpty()
        val qs = mutableListOf<Question>()
        var q: String? = null
        val opts = mutableListOf<String>()
        var answer = -1
        var why = ""
        fun flush() {
            val text = q
            val unique = opts.map { it.lowercase() }.distinct().size == opts.size
            if (text != null && opts.size >= 3 && unique && answer in opts.indices) qs += Question(text, opts.toList(), answer, why)
            q = null; opts.clear(); answer = -1; why = ""
        }
        for (l in lines) {
            val m = optionLine.find(l)
            when {
                Regex("^(Q\\d*|\\d+)[:.)]\\s*", RegexOption.IGNORE_CASE).containsMatchIn(l) && m == null -> {
                    flush(); q = l.replaceFirst(Regex("^(Q\\d*|\\d+)[:.)]\\s*", RegexOption.IGNORE_CASE), "").trim().takeIf { it.isNotEmpty() }
                }
                l.startsWith("Answer", true) -> {
                    val letter = Regex("^\\W*([A-Da-d])\\b").find(l.substringAfter(':', l.drop(6)))?.groupValues?.get(1)?.uppercase()
                    answer = letter?.let { it[0] - 'A' } ?: -1
                }
                l.startsWith("Why", true) || l.startsWith("Explanation", true) -> why = l.substringAfter(':').trim()
                m != null && q != null && opts.size < 4 -> opts += m.groupValues[2].trim()
            }
        }
        flush()
        val out = qs.filter { it.q.length > 3 }.map(::shuffled).take(count)
        if (out.isEmpty()) error("Couldn't make questions from that. Try clearer pages or a topic.")
        return QuizResult(title.take(60), out)
    }

    /** Small models favour the first option; mix the options so the answer moves around. */
    private fun shuffled(q: Question): Question {
        val order = q.options.indices.shuffled()
        return q.copy(options = order.map { q.options[it] }, answer = order.indexOf(q.answer))
    }
}
