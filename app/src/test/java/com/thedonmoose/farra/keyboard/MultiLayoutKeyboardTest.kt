package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.ui.buildPlacedKeys
import com.thedonmoose.farra.ui.hitTestKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiLayoutKeyboardTest {
    private val widthPx = 1240
    private val heightPx = 626

    @Test
    fun hitTestMatchesEveryPlacedKeyAndIgnoresAllSpacers() {
        for (layoutId in KeyboardLayoutId.entries) {
            val layout = KeyboardLayouts.forId(layoutId)
            for (layer in KeyboardLayer.entries) {
                val rows = layout.layers.getValue(layer)
                val placed = buildPlacedKeys(rows)
                assertTrue(placed.none { it.key.behavior is KeyBehavior.Spacer })

                for (item in placed) {
                    val cell = KeyGridGeometry.cellBounds(
                        rowIndex = item.rowIndex,
                        rowCount = rows.size,
                        startCol = item.startCol,
                        colSpan = item.key.colSpan,
                        totalCols = rows[item.rowIndex].totalCols,
                        widthPx = widthPx,
                        heightPx = heightPx,
                    )
                    val hit = hitTestKey(
                        x = cell.left + cell.width / 2f,
                        y = cell.top + cell.height / 2f,
                        widthPx = widthPx.toFloat(),
                        heightPx = heightPx.toFloat(),
                        rows = rows,
                    )
                    assertEquals("Center hit mismatch for ${item.key.id}", item.key.id, hit?.id)
                }

                rows.forEachIndexed { rowIndex, row ->
                    var col = 0
                    for (key in row.keys) {
                        if (key.behavior is KeyBehavior.Spacer) {
                            val cell = KeyGridGeometry.cellBounds(
                                rowIndex = rowIndex,
                                rowCount = rows.size,
                                startCol = col,
                                colSpan = key.colSpan,
                                totalCols = row.totalCols,
                                widthPx = widthPx,
                                heightPx = heightPx,
                            )
                            val hit = hitTestKey(
                                x = cell.left + cell.width / 2f,
                                y = cell.top + cell.height / 2f,
                                widthPx = widthPx.toFloat(),
                                heightPx = heightPx.toFloat(),
                                rows = rows,
                            )
                            assertNull("Spacer ${key.id} must not hit-test", hit)
                        }
                        col += key.colSpan
                    }
                }
            }
        }
    }

    @Test
    fun doubleTapShiftAndSingleTapDisengageWorkOnAllLayouts() {
        for (layoutId in KeyboardLayoutId.entries) {
            var nowMs = 0L
            val actions = mutableListOf<KeyboardAction>()
            val engine = KeyboardEngine(
                layout = KeyboardLayouts.forId(layoutId),
                listener = { actions += it },
                clockMs = { nowMs },
            )
            val shift = engine.currentRows().flattenKeys().first { it.isShiftKey }

            engine.onPointerDown(0, shift)
            engine.onPointerUp(0)
            nowMs = 150L
            engine.onPointerDown(0, shift)
            engine.onPointerUp(0)

            assertEquals(
                listOf(
                    KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                    KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
                    KeyboardAction.KeyDown(HidDescriptors.KEY_CAPS_LOCK),
                    KeyboardAction.KeyUp(HidDescriptors.KEY_CAPS_LOCK),
                ),
                actions,
            )

            actions.clear()
            engine.capsLockOn = true
            nowMs = 1_000L
            engine.onPointerDown(0, shift)
            engine.onPointerUp(0)

            assertEquals(
                listOf(
                    KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                    KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
                    KeyboardAction.KeyDown(HidDescriptors.KEY_CAPS_LOCK),
                    KeyboardAction.KeyUp(HidDescriptors.KEY_CAPS_LOCK),
                ),
                actions,
            )
        }
    }

    @Test
    fun longPressSecondaryWorksOnMechanical65AndSplitThumbPunctuation() {
        val cases = listOf(
            KeyboardLayoutId.MECHANICAL_65 to (KeyboardLayer.PRIMARY to listOf("-", "=", ";", ",", ".", "/")),
            KeyboardLayoutId.SPLIT_THUMB_HANDHELD to (
                KeyboardLayer.SYMBOLS to listOf("-", "=", "[", "]", "\\", "`", "/", ";", "'", ",", ".")
                ),
        )
        for ((layoutId, spec) in cases) {
            val (layer, labels) = spec
            for (label in labels) {
                var nowMs = 0L
                val actions = mutableListOf<KeyboardAction>()
                val secondaryEvents = mutableListOf<Pair<String, String>>()
                val engine = KeyboardEngine(
                    layout = KeyboardLayouts.forId(layoutId),
                    listener = { actions += it },
                    clockMs = { nowMs },
                    onSecondaryTyped = { key, typed -> secondaryEvents += key.id to typed },
                )
                if (layer == KeyboardLayer.SYMBOLS) {
                    val switchKey = engine.currentRows().flattenKeys()
                        .first { (it.behavior as? KeyBehavior.SwitchLayer)?.targetLayer == KeyboardLayer.SYMBOLS }
                    engine.onPointerDown(0, switchKey)
                    engine.onPointerUp(0)
                }
                val target = engine.currentRows().flattenKeys().first {
                    it.label == label && it.supportsLongPressSecondary
                }
                val usage = (target.behavior as KeyBehavior.HidKey).usageCode

                engine.onPointerDown(0, target)
                nowMs = LONG_PRESS_SECONDARY_TIMEOUT_MS
                engine.fireDueLongPresses()
                engine.onPointerUp(0)

                assertEquals(
                    "Long-press actions mismatch for $layoutId/$label",
                    listOf(
                        KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                        KeyboardAction.KeyDown(usage),
                        KeyboardAction.KeyUp(usage),
                        KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
                    ),
                    actions,
                )
                assertEquals(listOf(target.id to target.shiftedLabel!!), secondaryEvents)

                actions.clear()
                secondaryEvents.clear()
                val shift = engine.currentRows().flattenKeys().first { it.isShiftKey }
                engine.onPointerDown(1, shift)
                engine.onPointerDown(0, target)
                nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
                engine.fireDueLongPresses()
                engine.onPointerUp(0)
                engine.onPointerUp(1)

                assertEquals(
                    "Shifted long-press actions mismatch for $layoutId/$label",
                    listOf(
                        KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                        KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
                        KeyboardAction.KeyDown(usage),
                        KeyboardAction.KeyUp(usage),
                        KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                        KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
                    ),
                    actions,
                )
                assertEquals(listOf(target.id to target.label), secondaryEvents)
            }
        }
    }

    private fun List<KeyRow>.flattenKeys(): List<KeySpec> = flatMap { it.keys }
}
