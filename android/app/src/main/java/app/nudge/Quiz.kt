package app.nudge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.ZipInputStream

/** One piece of study material: extracted text, or photos/scanned pages whose words are read on the phone. */
data class Material(val name: String, val text: String = "", val images: List<Bitmap> = emptyList()) {
    val isText get() = images.isEmpty()
}

data class QuizResult(val title: String, val questions: List<Question>)

/** Turns study material into quiz questions, entirely on the phone. */
object Quiz {
    const val MAX_ITEMS = 5
    private const val MAX_PAGES = 8
    private const val MAX_TEXT = 8_000
    private const val IMAGE_SIDE = 1600

    suspend fun load(context: Context, uri: Uri): Material = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment ?: "file"
        val mime = cr.getType(uri) ?: guessMime(name)
        when {
            mime == "application/pdf" -> pdf(context, uri, name)
            else -> {
                val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't open $name")
                when {
                    mime.startsWith("image/") -> Material(name, images = listOf(image(bytes)))
                    mime.contains("wordprocessingml") || name.endsWith(".docx", true) ->
                        Material(name, officeText(bytes, Regex("word/document\\.xml"), "w:p"))
                    mime.contains("presentationml") || name.endsWith(".pptx", true) ->
                        Material(name, officeText(bytes, Regex("ppt/slides/slide\\d+\\.xml"), "a:p"))
                    else -> Material(name, String(bytes).take(MAX_TEXT).ifBlank { error("No text found in $name") })
                }
            }
        }
    }

    fun fromBitmap(name: String, bmp: Bitmap) = Material(name, images = listOf(scaled(bmp)))

    suspend fun generate(context: Context, topic: String, tag: String, count: Int, materials: List<Material>): QuizResult {
        val text = withContext(Dispatchers.Default) {
            materials.map { m -> m.name to (m.text.ifBlank { Ocr.read(m.images) }) }
        }.filter { it.second.isNotBlank() }
            .joinToString("\n\n") { "[${it.first}]\n${it.second}" }
            .take(MAX_TEXT)
        if (text.isBlank() && topic.isBlank()) error("No words found in that material. Try a clearer photo or type a topic.")
        return LocalAi.quiz(context, topic, tag, count, text)
    }

    private fun guessMime(s: String) = when {
        s.endsWith(".pdf", true) -> "application/pdf"
        s.endsWith(".jpg", true) || s.endsWith(".jpeg", true) || s.endsWith(".png", true) || s.endsWith(".webp", true) -> "image/jpeg"
        else -> "text/plain"
    }

    private fun image(bytes: ByteArray): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= IMAGE_SIDE) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("That image couldn't be read")
        return scaled(bmp)
    }

    private fun scaled(bmp: Bitmap): Bitmap {
        val s = IMAGE_SIDE.toFloat() / maxOf(bmp.width, bmp.height)
        return if (s >= 1f) bmp else Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
    }

    /** Uses the PDF's own text where Android can read it, otherwise reads the words on the first pages. */
    private fun pdf(context: Context, uri: Uri, name: String): Material {
        val fd = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Couldn't open $name")
        PdfRenderer(fd).use { pdf ->
            if (Build.VERSION.SDK_INT >= 35) {
                val text = StringBuilder()
                for (i in 0 until pdf.pageCount) {
                    if (text.length > MAX_TEXT) break
                    pdf.openPage(i).use { p -> p.textContents.forEach { text.append(it.text).append('\n') } }
                }
                if (text.trim().length > 200) return Material(name, text.toString().trim().take(MAX_TEXT))
            }
            val pages = (0 until minOf(pdf.pageCount, MAX_PAGES)).map { i ->
                pdf.openPage(i).use { p ->
                    val s = IMAGE_SIDE.toFloat() / maxOf(p.width, p.height)
                    Bitmap.createBitmap((p.width * s).toInt().coerceAtLeast(1), (p.height * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
            if (pages.isEmpty()) error("That PDF has no pages")
            return Material(name, images = pages)
        }
    }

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
        return out.toString().trim().take(MAX_TEXT).ifBlank { error("No text found in that file") }
    }
}
