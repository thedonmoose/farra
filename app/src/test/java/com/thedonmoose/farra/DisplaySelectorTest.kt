package com.thedonmoose.farra

import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplaySelectorTest {

    @Test
    fun `selects active secondary display in dual-display setup`() {
        val displays = listOf(
            DisplayCandidate(
                displayId = Display.DEFAULT_DISPLAY,
                isValid = true,
                state = Display.STATE_ON,
                flags = Display.FLAG_SECURE,
                hasProductInfo = true,
            ),
            DisplayCandidate(
                displayId = 1,
                isValid = true,
                state = Display.STATE_ON,
                flags = Display.FLAG_PRESENTATION,
                hasProductInfo = true,
            ),
        )

        assertEquals(1, selectSecondaryDisplayId(displays))
    }

    @Test
    fun `falls back to default display on single-display device`() {
        val displays = listOf(
            DisplayCandidate(
                displayId = Display.DEFAULT_DISPLAY,
                isValid = true,
                state = Display.STATE_ON,
                flags = Display.FLAG_SECURE,
                hasProductInfo = true,
            ),
        )

        assertEquals(Display.DEFAULT_DISPLAY, selectSecondaryDisplayId(displays))
        assertEquals(Display.DEFAULT_DISPLAY, selectSecondaryDisplayId(emptyList()))
    }

    @Test
    fun `ignores secondary display when state is off or doze`() {
        val displays = listOf(
            DisplayCandidate(
                displayId = Display.DEFAULT_DISPLAY,
                isValid = true,
                state = Display.STATE_ON,
                flags = 0,
                hasProductInfo = true,
            ),
            DisplayCandidate(
                displayId = 4,
                isValid = true,
                state = Display.STATE_OFF,
                flags = Display.FLAG_PRESENTATION,
                hasProductInfo = true,
            ),
            DisplayCandidate(
                displayId = 5,
                isValid = true,
                state = Display.STATE_DOZE,
                flags = Display.FLAG_PRESENTATION,
                hasProductInfo = true,
            ),
            DisplayCandidate(
                displayId = 6,
                isValid = false,
                state = Display.STATE_ON,
                flags = Display.FLAG_PRESENTATION,
                hasProductInfo = true,
            ),
        )

        assertEquals(Display.DEFAULT_DISPLAY, selectSecondaryDisplayId(displays))
    }

    @Test
    fun `ignores private and unflagged virtual displays`() {
        val displays = listOf(
            DisplayCandidate(
                displayId = Display.DEFAULT_DISPLAY,
                isValid = true,
                state = Display.STATE_ON,
                flags = 0,
                hasProductInfo = true,
            ),
            DisplayCandidate(
                displayId = 2,
                isValid = true,
                state = Display.STATE_ON,
                flags = Display.FLAG_PRIVATE or Display.FLAG_PRESENTATION,
                hasProductInfo = true,
            ),
            DisplayCandidate(
                displayId = 3,
                isValid = true,
                state = Display.STATE_ON,
                flags = 0,
                hasProductInfo = false,
            ),
        )

        assertEquals(Display.DEFAULT_DISPLAY, selectSecondaryDisplayId(displays))
    }

    @Test
    fun `selects non-contiguous active secondary display ID`() {
        val displays = listOf(
            DisplayCandidate(
                displayId = Display.DEFAULT_DISPLAY,
                isValid = true,
                state = Display.STATE_ON,
                flags = Display.FLAG_SECURE,
                hasProductInfo = true,
            ),
            DisplayCandidate(
                displayId = 4,
                isValid = true,
                state = Display.STATE_ON,
                flags = Display.FLAG_PRESENTATION or Display.FLAG_SECURE,
                hasProductInfo = true,
            ),
        )

        assertEquals(4, selectSecondaryDisplayId(displays))
    }

    @Test
    fun `prefers presentation physical display over fallback display`() {
        val displays = listOf(
            DisplayCandidate(
                displayId = 2,
                isValid = true,
                state = Display.STATE_ON,
                flags = 0,
                hasProductInfo = true,
            ),
            DisplayCandidate(
                displayId = 4,
                isValid = true,
                state = Display.STATE_ON,
                flags = Display.FLAG_PRESENTATION,
                hasProductInfo = true,
            ),
        )

        assertEquals(4, selectSecondaryDisplayId(displays))
    }
}
