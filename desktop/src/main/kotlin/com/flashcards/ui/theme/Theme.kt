package com.flashcards.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import com.flashcards.ocr.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Indigo = Color(0xFF4F5BD5)

private val LightScheme = lightColorScheme(primary = Indigo)
private val DarkScheme = darkColorScheme(primary = Color(0xFFB9C0FF))

/** Follows the system light / dark mode. */
@Composable
fun FlashcardsTheme(content: @Composable () -> Unit) {
    val dark = if (Platform.isLinux) linuxDarkMode() else isSystemInDarkTheme()
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}

/** Compose Desktop cannot see the Linux dark-mode setting, so read it and re-check every few seconds. */
@Composable
private fun linuxDarkMode(): Boolean {
    val dark by produceState(initialValue = LinuxDarkMode.detect()) {
        while (true) {
            delay(3_000)
            value = withContext(Dispatchers.IO) { LinuxDarkMode.detect() }
        }
    }
    return dark
}

internal object LinuxDarkMode {
    /** Portal setting first (GNOME, KDE, Hyprland with xdg-desktop-portal), then gsettings, then GTK_THEME. */
    fun detect(): Boolean {
        portal()?.let { return it }
        gsettings("color-scheme")?.let { v ->
            if ("prefer-dark" in v) return true
            if ("prefer-light" in v) return false
        }
        gsettings("gtk-theme")?.let { return it.contains("dark", ignoreCase = true) }
        System.getenv("GTK_THEME")?.let { return it.contains("dark", ignoreCase = true) }
        return false
    }

    /** org.freedesktop.appearance color-scheme: 1 = dark, 2 = light, 0 = no preference. */
    private fun portal(): Boolean? {
        val out = run(
            "gdbus", "call", "--session", "--dest", "org.freedesktop.portal.Desktop",
            "--object-path", "/org/freedesktop/portal/desktop",
            "--method", "org.freedesktop.portal.Settings.Read", "org.freedesktop.appearance", "color-scheme",
        ) ?: return null
        return when (Regex("uint32 (\\d)").find(out)?.groupValues?.get(1)) {
            "1" -> true
            "2" -> false
            else -> null
        }
    }

    private fun gsettings(key: String) = run("gsettings", "get", "org.gnome.desktop.interface", key)

    private fun run(vararg cmd: String): String? = runCatching {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) { p.destroyForcibly(); return null }
        if (p.exitValue() == 0) out.trim() else null
    }.getOrNull()
}
