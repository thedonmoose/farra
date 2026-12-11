package com.thedonmoose.farra.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreTriggerTest {
    private val none = RestorePermissions(notificationsGranted = false, overlayGranted = false)
    private val all = RestorePermissions(notificationsGranted = true, overlayGranted = true)

    @Test
    fun labelsMatchSpec() {
        assertEquals(listOf("None", "Notification", "Floating Pill"), RestoreTrigger.entries.map { it.label })
    }

    @Test
    fun effectiveTriggerKeepsConfiguredWhenPermitted() {
        assertEquals(RestoreTrigger.NOTIFICATION, resolveEffectiveRestoreTrigger(RestoreTrigger.NOTIFICATION, all))
        assertEquals(RestoreTrigger.FLOATING_PILL, resolveEffectiveRestoreTrigger(RestoreTrigger.FLOATING_PILL, all))
        assertEquals(RestoreTrigger.NONE, resolveEffectiveRestoreTrigger(RestoreTrigger.NONE, none))
    }

    @Test
    fun effectiveTriggerFallsBackToNoneWhenPermissionRevoked() {
        assertEquals(RestoreTrigger.NONE, resolveEffectiveRestoreTrigger(RestoreTrigger.NOTIFICATION, none))
        assertEquals(RestoreTrigger.NONE, resolveEffectiveRestoreTrigger(RestoreTrigger.FLOATING_PILL, none))
    }

    @Test
    fun effectiveTriggerChecksOnlyItsOwnPermission() {
        val overlayOnly = RestorePermissions(notificationsGranted = false, overlayGranted = true)
        val notificationsOnly = RestorePermissions(notificationsGranted = true, overlayGranted = false)
        assertEquals(RestoreTrigger.NONE, resolveEffectiveRestoreTrigger(RestoreTrigger.NOTIFICATION, overlayOnly))
        assertEquals(RestoreTrigger.NONE, resolveEffectiveRestoreTrigger(RestoreTrigger.FLOATING_PILL, notificationsOnly))
    }

    @Test
    fun selectionStepSavesOrRequestsMatchingPermission() {
        assertEquals(RestoreSelectionStep.SAVE, restoreSelectionStep(RestoreTrigger.NONE, none))
        assertEquals(RestoreSelectionStep.SAVE, restoreSelectionStep(RestoreTrigger.NOTIFICATION, all))
        assertEquals(RestoreSelectionStep.SAVE, restoreSelectionStep(RestoreTrigger.FLOATING_PILL, all))
        assertEquals(
            RestoreSelectionStep.REQUEST_NOTIFICATION_PERMISSION,
            restoreSelectionStep(RestoreTrigger.NOTIFICATION, none),
        )
        assertEquals(
            RestoreSelectionStep.REQUEST_OVERLAY_PERMISSION,
            restoreSelectionStep(RestoreTrigger.FLOATING_PILL, none),
        )
    }
}
