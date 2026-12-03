package com.flashcards.ui

import com.flashcards.ocr.Platform
import org.json.JSONArray
import java.util.concurrent.TimeUnit

/**
 * Display tweaks for Linux, applied before any window exists (AWT reads these once).
 *
 * The app runs through XWayland on Wayland desktops. Two things go wrong there by default:
 *  - Tiling compositors (Hyprland, sway) do not reparent windows, and without
 *    `_JAVA_AWT_WM_NONREPARENTING=1` Java never learns its real size, so the content is clipped
 *    or shrunk when the window is tiled or resized. The toolkit reads that variable natively,
 *    so it cannot be set from here; the .deb's menu entry sets it instead (see
 *    desktop/build.gradle.kts), and from a terminal you export it yourself.
 *  - Hyprland's `xwayland:force_zero_scaling` gives X clients unscaled pixels (sharp, but no
 *    scale factor), so a fractional monitor scale has to be applied by the app itself.
 */
object LinuxDisplay {
    fun configure() {
        if (!Platform.isLinux) return
        if (System.getProperty("sun.java2d.uiScale") != null || System.getenv("GDK_SCALE") != null) return
        if (System.getenv("HYPRLAND_INSTANCE_SIGNATURE") == null) return
        val scale = hyprlandXwaylandScale() ?: return
        if (scale != 1.0) System.setProperty("sun.java2d.uiScale", scale.toString())
    }

    private fun hyprlandXwaylandScale(): Double? {
        val option = run("hyprctl", "getoption", "xwayland:force_zero_scaling", "-j") ?: return null
        if (!forceZeroScaling(option)) return null // Hyprland is already scaling X windows
        return focusedMonitorScale(run("hyprctl", "monitors", "-j") ?: return null)
    }

    internal fun forceZeroScaling(json: String): Boolean = Regex(""""int"\s*:\s*(\d+)""").find(json)?.groupValues?.get(1) == "1"

    /** The scale of the focused monitor (or the first one), clamped to something sensible. */
    internal fun focusedMonitorScale(json: String): Double? = runCatching {
        val monitors = JSONArray(json)
        val list = (0 until monitors.length()).map { monitors.getJSONObject(it) }
        val m = list.firstOrNull { it.optBoolean("focused") } ?: list.firstOrNull() ?: return null
        m.getDouble("scale").takeIf { it in 0.5..4.0 }
    }.getOrNull()

    private fun run(vararg cmd: String): String? = runCatching {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(2, TimeUnit.SECONDS)) { p.destroyForcibly(); return null }
        if (p.exitValue() == 0) out else null
    }.getOrNull()
}
