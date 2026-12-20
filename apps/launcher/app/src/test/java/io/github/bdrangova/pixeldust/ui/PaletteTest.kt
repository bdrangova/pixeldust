package io.github.bdrangova.pixeldust.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    @Test fun bothThemesKeepTextAndFocusLegible() {
        for (c in listOf(Night, Frost)) {
            for (background in listOf(c.canvas, c.surface, c.raised)) {
                for (foreground in listOf(c.text, c.quiet, c.ring)) {
                    assertTrue(contrast(foreground, background) >= 4.5f)
                }
            }
            assertTrue(contrast(c.onAccent, c.accent) >= 4.5f)
            assertTrue(contrast(c.edge, c.canvas) >= 3f)
        }
    }
}
