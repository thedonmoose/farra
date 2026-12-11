package com.thedonmoose.farra.restore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SecondaryHomeResolverTest {
    private val system = SecondaryHomeCandidate("com.android.launcher3", "SecondaryDisplayLauncher", true)
    private val thirdParty = SecondaryHomeCandidate("rip.moth.cocoonshell", "ExternalDisplayActivity", false)
    private val other = SecondaryHomeCandidate("com.other", "OtherHome", false)

    @Test
    fun prefersDefaultHomePackage() {
        assertEquals(thirdParty, selectSecondaryHomeComponent("rip.moth.cocoonshell", listOf(system, thirdParty)))
    }

    @Test
    fun ignoresAndroidResolverPackage() {
        assertEquals(system, selectSecondaryHomeComponent("android", listOf(thirdParty, system)))
    }

    @Test
    fun fallsBackToSystemWhenDefaultHasNoSecondaryHome() {
        assertEquals(system, selectSecondaryHomeComponent("com.missing", listOf(thirdParty, system)))
        assertEquals(system, selectSecondaryHomeComponent(null, listOf(thirdParty, system)))
    }

    @Test
    fun fallsBackToFirstNonSystem() {
        assertEquals(thirdParty, selectSecondaryHomeComponent(null, listOf(thirdParty, other)))
    }

    @Test
    fun emptyListReturnsNull() {
        assertNull(selectSecondaryHomeComponent("rip.moth.cocoonshell", emptyList()))
    }
}
