package com.flashcards.ocr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.Image
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max

class OcrResult(
    /** Recognized text, one line per recognized line. */
    val text: String,
    /** The image that was fed to the recognizer, for the on-screen preview. */
    val processed: BufferedImage,
)

/** Which operating system the app is running on; decides OCR backend, wording and paths. */
object Platform {
    private val name = System.getProperty("os.name").orEmpty()
    val isWindows = name.startsWith("Windows")
    val isLinux = name.startsWith("Linux")

    /** The OS shortcut for snipping part of the screen to the clipboard. */
    val snipHint: String get() = if (isWindows) "Win+Shift+S" else "your screenshot tool's copy-to-clipboard option"

    /** Where text recognition comes from, for user-facing help text. */
    val ocrSource: String get() = if (isWindows) "Windows" else "Tesseract"
}

/**
 * Offline text recognition. Windows uses the OCR engine built into the OS; Linux uses the
 * `tesseract` command-line program (package `tesseract-ocr` plus a language pack).
 */
object Ocr {
    /** Small screenshots read much better when enlarged first. */
    private const val MIN_EDGE = 1200

    suspend fun recognize(file: File): OcrResult = withContext(Dispatchers.IO) {
        val image = ImageIO.read(file) ?: error("Not an image file this app can read")
        recognize(image)
    }

    suspend fun recognize(image: BufferedImage): OcrResult {
        val prepared = resize(image)
        return if (Platform.isWindows) WindowsOcr.recognize(prepared) else TesseractOcr.recognize(prepared)
    }

    /** The image on the clipboard (e.g. a screenshot snip), or null. */
    fun clipboardImage(): BufferedImage? {
        runCatching {
            val clip = Toolkit.getDefaultToolkit().systemClipboard
            if (clip.isDataFlavorAvailable(DataFlavor.imageFlavor)) {
                return toBuffered(clip.getData(DataFlavor.imageFlavor) as Image)
            }
        }
        // On Wayland the AWT clipboard (XWayland) often cannot see images copied by native
        // apps, so ask the compositor's clipboard tools directly.
        return if (Platform.isLinux) TesseractOcr.nativeClipboardImage()?.let(::toBuffered) else null
    }

    internal fun toBuffered(img: Image): BufferedImage {
        if (img is BufferedImage && img.type == BufferedImage.TYPE_INT_RGB) return img
        val w = img.getWidth(null)
        val h = img.getHeight(null)
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().run {
                color = Color.WHITE
                fillRect(0, 0, w, h)
                drawImage(img, 0, 0, null)
                dispose()
            }
        }
    }

    private fun resize(src: BufferedImage): BufferedImage {
        val edge = max(src.width, src.height)
        val scale = when {
            edge > WindowsOcr.MAX_EDGE -> WindowsOcr.MAX_EDGE.toDouble() / edge
            edge < MIN_EDGE -> minOf(MIN_EDGE.toDouble() / edge, 3.0)
            else -> 1.0
        }
        if (scale == 1.0) return toBuffered(src)
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().run {
                setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                color = Color.WHITE
                fillRect(0, 0, w, h)
                drawImage(src, 0, 0, w, h, null)
                dispose()
            }
        }
    }
}
