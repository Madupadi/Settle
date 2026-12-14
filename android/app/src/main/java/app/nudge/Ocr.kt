package app.nudge

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Reads the words in photos and scanned pages with ML Kit's bundled, offline text recognizer. */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun read(images: List<Bitmap>): String =
        images.joinToString("\n") { Tasks.await(recognizer.process(InputImage.fromBitmap(it, 0))).text }.trim()
}
