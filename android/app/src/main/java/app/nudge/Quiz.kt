package app.nudge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** One piece of study material, ready to send: an image or PDF as base64, or extracted text. */
data class Material(val name: String, val mime: String, val data: String, val isText: Boolean) {
    val size get() = data.length
}

data class QuizResult(val title: String, val questions: List<Question>)

/** Turns study material into quiz questions with the Nudge quiz service. Only quiz creation goes online. */
object Quiz {
    /** Quizzes are made here, not in the editor, so closing the editor or the app being recreated never loses one. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val making = MutableStateFlow(0)

    const val MAX_ITEMS = 5
    private const val MAX_TOTAL = 4_000_000 // the service accepts about 4.5 MB per request

    suspend fun load(context: Context, uri: Uri): Material = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val mime = cr.getType(uri) ?: guessMime(uri.toString())
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment ?: "file"
        val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't open $name")
        when {
            mime.startsWith("image/") -> Material(name, "image/jpeg", b64(shrink(bytes)), false)
            mime == "application/pdf" -> Material(name, mime, b64(bytes), false)
            mime.contains("wordprocessingml") || name.endsWith(".docx", true) ->
                Material(name, "text/plain", officeText(bytes, Regex("word/document\\.xml"), "w:p"), true)
            mime.contains("presentationml") || name.endsWith(".pptx", true) ->
                Material(name, "text/plain", officeText(bytes, Regex("ppt/slides/slide\\d+\\.xml"), "a:p"), true)
            else -> Material(name, "text/plain", String(bytes).take(200_000), true)
        }
    }

    private fun guessMime(s: String) = when {
        s.endsWith(".pdf", true) -> "application/pdf"
        s.endsWith(".jpg", true) || s.endsWith(".jpeg", true) || s.endsWith(".png", true) -> "image/jpeg"
        else -> "text/plain"
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    private fun shrink(bytes: ByteArray): ByteArray {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("That image couldn't be read")
        return jpeg(scaled(bmp))
    }

    private fun scaled(bmp: Bitmap): Bitmap {
        val max = 1600
        val s = max.toFloat() / maxOf(bmp.width, bmp.height)
        return if (s >= 1f) bmp else Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
    }

    private fun jpeg(bmp: Bitmap) = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()

    /** Pulls the words out of a Word or PowerPoint file, one paragraph per line. */
    private fun officeText(bytes: ByteArray, part: Regex, paragraph: String): String {
        val out = StringBuilder()
        ZipInputStream(bytes.inputStream()).use { zip ->
            var e = zip.nextEntry
            val parts = sortedMapOf<String, String>()
            while (e != null) {
                if (part.matches(e.name)) parts[e.name.padStart(40)] = String(zip.readBytes())
                e = zip.nextEntry
            }
            parts.values.forEach { xml ->
                out.append(
                    xml.replace("</$paragraph>", "\n").replace(Regex("<[^>]+>"), "")
                        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'"),
                ).append('\n')
            }
        }
        return out.toString().trim().take(200_000).ifBlank { error("No text found in that file") }
    }

    /** Asks the service for [count] multiple-choice questions. Runs off the main thread. */
    suspend fun generate(topic: String, tag: String, count: Int, materials: List<Material>): QuizResult = withContext(Dispatchers.IO) {
        val total = materials.sumOf { it.size }
        if (total > MAX_TOTAL) error("That's too much material for one quiz. Try fewer pages or a smaller file.")
        val body = JSONObject().apply {
            put("topic", topic)
            put("tag", tag)
            put("count", count)
            put("files", JSONArray().apply {
                materials.forEach { m -> put(JSONObject().put("name", m.name).put("mime", m.mime).put("data", m.data).put("text", m.isText)) }
            })
        }.toString().toByteArray()
        val conn = (URL(BuildConfig.QUIZ_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("X-Nudge-App", "android")
        }
        try {
            conn.outputStream.use { it.write(body) }
            val ok = conn.responseCode in 200..299
            val text = (if (ok) conn.inputStream else conn.errorStream)?.use { String(it.readBytes()) }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (!ok) error(json?.optString("error")?.ifBlank { null } ?: "The quiz service didn't answer (${conn.responseCode}).")
            val arr = json?.optJSONArray("questions") ?: error("The quiz came back empty. Try again.")
            val qs = (0 until arr.length()).mapNotNull { runCatching { Question.fromJson(arr.getJSONObject(it)) }.getOrNull() }
                .filter { it.options.size >= 2 && it.answer in it.options.indices }
            if (qs.isEmpty()) error("The quiz came back empty. Try again.")
            QuizResult(json!!.optString("title", "").orEmpty().take(60), qs)
        } catch (e: java.io.IOException) {
            error("No connection. Making a quiz needs the internet; your notes don't.")
        } finally {
            conn.disconnect()
        }
    }
}
