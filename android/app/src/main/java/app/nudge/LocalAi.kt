package app.nudge

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ResponseFormat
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
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The on-device quiz writer: Gemma 4 E2B (Apache 2.0) run with Google AI Edge LiteRT-LM.
 * The model is downloaded once; after that quizzes are written with no internet.
 */
object LocalAi {
    private const val FILE = "gemma-4-E2B-it.litertlm"
    private const val URL =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/7fa1d78473894f7e736a21d920c3aa80f950c0db/$FILE"
    const val SIZE = 2_583_085_056L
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

    /** Under about 6 GB of RAM the model may not load or may be very slow. */
    fun lowMemory(ctx: Context): Boolean {
        val info = ActivityManager.MemoryInfo()
        ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        return info.totalMem < 5_500_000_000L
    }

    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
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
            .setDescription("Gemma 4, about 2.6 GB. Needed once.")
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
                        finish(app, State.Failed("The download failed. Check your connection and space (2.6 GB), then try again."))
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

    private val schema = """
        {"type":"object","properties":{
          "title":{"type":"string"},
          "questions":{"type":"array","items":{"type":"object","properties":{
            "q":{"type":"string"},
            "options":{"type":"array","items":{"type":"string"}},
            "answer":{"type":"integer"},
            "explain":{"type":"string"}},
            "required":["q","options","answer","explain"]}}},
         "required":["title","questions"]}
    """.trimIndent()

    private var mainGpu: Boolean? = null
    private var visionGpu: Boolean? = null

    private fun engine(ctx: Context, withImages: Int): Engine {
        val path = file(ctx).path
        val mains = mainGpu?.let { listOf(it) } ?: listOf(true, false)
        val visions = if (withImages == 0) listOf(null) else visionGpu?.let { listOf(it) } ?: listOf(true, false)
        var last: Throwable? = null
        for (m in mains) for (v in visions) {
            val e = Engine(
                EngineConfig(
                    modelPath = path,
                    backend = if (m) Backend.GPU() else Backend.CPU(),
                    visionBackend = v?.let { if (it) Backend.GPU() else Backend.CPU() },
                    maxNumTokens = 6144,
                    maxNumImages = if (withImages > 0) withImages else null,
                    cacheDir = ctx.cacheDir.path,
                ),
            )
            try {
                e.initialize()
                mainGpu = m
                if (v != null) visionGpu = v
                return e
            } catch (t: Throwable) {
                last = t
                runCatching { e.close() }
            }
        }
        throw IllegalStateException("The quiz maker couldn't start on this phone.", last)
    }

    /** Writes [count] multiple-choice questions from [topic] and the study material. */
    suspend fun quiz(ctx: Context, topic: String, tag: String, count: Int, text: String, images: List<Bitmap>): QuizResult =
        withContext(Dispatchers.IO) {
            if (_state.value != State.Ready) error("Download the quiz maker first.")
            busy.withLock {
                val app = ctx.applicationContext
                val pics = images.take(Quiz.MAX_IMAGES)
                val engine = try { engine(app, pics.size) } catch (t: Throwable) {
                    error(if (t.cause is OutOfMemoryError) "This phone ran out of memory making the quiz." else "The quiz maker couldn't start on this phone.")
                }
                try {
                    engine.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(
                                "You write short multiple-choice quizzes that test real understanding. " +
                                    "Answer only with JSON that matches the requested shape.",
                            ),
                            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7),
                            maxOutputToken = 140 * count + 120,
                            enableResponseFormat = true,
                        ),
                    ).use { convo ->
                        val parts = mutableListOf<Content>()
                        pics.forEach { parts += Content.ImageBytes(tga(it)) }
                        parts += Content.Text(prompt(topic, tag, count, text, pics.size))
                        val reply = convo.sendMessage(
                            Contents.of(parts),
                            extraContext = mapOf("enable_thinking" to false),
                            responseFormat = ResponseFormat.json(schema),
                        )
                        val out = reply.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                        parse(out, count)
                    }
                } finally {
                    runCatching { engine.close() }
                }
            }
        }

    private fun prompt(topic: String, tag: String, count: Int, text: String, pics: Int) = buildString {
        append("Write exactly $count multiple-choice questions")
        if (pics > 0 || text.isNotBlank()) append(" based on the study material")
        if (topic.isNotBlank()) append(if (pics > 0 || text.isNotBlank()) ", focusing on: $topic" else " about: $topic")
        if (tag.isNotBlank()) append(" (subject: $tag)")
        append(". Each question is under 25 words and has exactly 4 short options, one of them correct. ")
        append("\"answer\" is the 0-based index of the correct option. \"explain\" is one short sentence. ")
        append("\"title\" names the quiz in at most 5 words.")
        if (text.isNotBlank()) append("\n\nStudy material:\n").append(text)
    }

    private fun parse(raw: String, count: Int): QuizResult {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) error("The quiz came back empty. Try again.")
        val json = runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrElse { error("The quiz came out garbled. Try again.") }
        val arr = json.optJSONArray("questions") ?: error("The quiz came back empty. Try again.")
        val qs = (0 until arr.length()).mapNotNull { runCatching { Question.fromJson(arr.getJSONObject(it)) }.getOrNull() }
            .filter { it.q.isNotBlank() && it.options.size >= 2 && it.answer in it.options.indices }
            .map(::shuffled)
            .take(count)
        if (qs.isEmpty()) error("Couldn't make questions from that. Try clearer pages or a topic.")
        return QuizResult(json.optString("title").take(60), qs)
    }

    /** Small models favour the first option; mix the options so the answer moves around. */
    private fun shuffled(q: Question): Question {
        val order = q.options.indices.shuffled()
        return q.copy(options = order.map { q.options[it] }, answer = order.indexOf(q.answer))
    }

    /** LiteRT-LM takes raw images as uncompressed 32-bit TGA. */
    private fun tga(src: Bitmap): ByteArray {
        val bmp = if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        val out = ByteArray(20 + w * h * 4)
        out[0] = 2; out[2] = 2
        out[12] = (w and 0xFF).toByte(); out[13] = (w shr 8 and 0xFF).toByte()
        out[14] = (h and 0xFF).toByte(); out[15] = (h shr 8 and 0xFF).toByte()
        out[16] = 32; out[17] = 0x28
        ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).apply { position(20) }.asIntBuffer().put(px)
        return out
    }

    @Suppress("unused")
    private fun jpeg(b: Bitmap) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}
