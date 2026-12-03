package com.flashcards

import com.flashcards.ui.LinuxDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinuxDisplayTest {
    @Test
    fun readsForceZeroScalingOption() {
        assertTrue(LinuxDisplay.forceZeroScaling("""{"option": "xwayland:force_zero_scaling", "int": 1, "set": true}"""))
        assertFalse(LinuxDisplay.forceZeroScaling("""{"option": "xwayland:force_zero_scaling", "int": 0, "set": false}"""))
    }

    @Test
    fun picksFocusedMonitorScale() {
        val json = """[{"name":"A","scale":1.0,"focused":false},{"name":"B","scale":1.25,"focused":true}]"""
        assertEquals(1.25, LinuxDisplay.focusedMonitorScale(json)!!, 0.0)
        assertEquals(1.0, LinuxDisplay.focusedMonitorScale("""[{"scale":1.0}]""")!!, 0.0)
        assertNull(LinuxDisplay.focusedMonitorScale("[]"))
        assertNull(LinuxDisplay.focusedMonitorScale("nonsense"))
    }
}
