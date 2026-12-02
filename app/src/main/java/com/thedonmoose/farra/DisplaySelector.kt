package com.thedonmoose.farra

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display

internal data class DisplayCandidate(
    val displayId: Int,
    val isValid: Boolean,
    val state: Int,
    val flags: Int,
    val hasProductInfo: Boolean = false,
)

internal fun selectSecondaryDisplayId(displays: List<DisplayCandidate>): Int {
    val best = displays
        .asSequence()
        .filter { candidate ->
            candidate.displayId > Display.DEFAULT_DISPLAY &&
                candidate.isValid &&
                candidate.state == Display.STATE_ON &&
                (candidate.flags and Display.FLAG_PRIVATE) == 0 &&
                ((candidate.flags and Display.FLAG_PRESENTATION) != 0 || candidate.hasProductInfo)
        }
        .sortedWith(
            compareByDescending<DisplayCandidate> { (it.flags and Display.FLAG_PRESENTATION) != 0 }
                .thenByDescending { it.hasProductInfo }
                .thenBy { it.displayId },
        )
        .firstOrNull()

    return best?.displayId ?: Display.DEFAULT_DISPLAY
}

internal fun selectLaunchDisplayId(context: Context): Int {
    val displayManager = context.getSystemService(DisplayManager::class.java)
        ?: return Display.DEFAULT_DISPLAY
    val candidates = displayManager.displays.map { display ->
        DisplayCandidate(
            displayId = display.displayId,
            isValid = display.isValid,
            state = display.state,
            flags = display.flags,
            hasProductInfo = display.deviceProductInfo != null,
        )
    }
    return selectSecondaryDisplayId(candidates)
}
