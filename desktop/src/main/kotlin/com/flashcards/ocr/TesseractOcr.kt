package com.flashcards.ocr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

/** Linux backend: runs the `tesseract` program, which must be installed (`tesseract-ocr`). */
internal object TesseractOcr {
    suspend fun recognize(prepared: BufferedImage): OcrResult = withContext(Dispatchers.IO) {
        val png = File.createTempFile("flashcards-scan", ".png")
        val errLog = File.createTempFile("flashcards-ocr", ".log")
        try {
            ImageIO.write(prepared, "png", png)
            val process = try {
                // --psm 3: fully automatic page segmentation, which handles columns and lists.
                ProcessBuilder("tesseract", png.absolutePath, "stdout", "--psm", "3")
                    .redirectError(errLog).start()
            } catch (e: IOException) {
                error("Tesseract is not installed. Install it with your package manager (e.g. sudo apt install tesseract-ocr).")
            }
            val out = process.inputStream.bufferedReader(Charsets.UTF_8).readText()
            if (!process.waitFor(60, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                error("Text recognition timed out")
            }
            if (process.exitValue() != 0) {
                error(errLog.readText().lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: "Text recognition failed")
            }
            OcrResult(out.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }.joinToString("\n"), prepared)
        } finally {
            png.delete()
            errLog.delete()
        }
    }

    /** An image on the clipboard via wl-paste (Wayland) or xclip (X11), or null. */
    fun nativeClipboardImage(): BufferedImage? {
        val commands = listOf(
            listOf("wl-paste", "--no-newline", "--type", "image/png"),
            listOf("xclip", "-selection", "clipboard", "-t", "image/png", "-o"),
        )
        for (cmd in commands) {
            val image = runCatching {
                val p = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
                val bytes = p.inputStream.readBytes()
                if (!p.waitFor(5, TimeUnit.SECONDS)) p.destroyForcibly()
                if (bytes.isEmpty()) null else ImageIO.read(bytes.inputStream())
            }.getOrNull()
            if (image != null) return image
        }
        return null
    }
}
