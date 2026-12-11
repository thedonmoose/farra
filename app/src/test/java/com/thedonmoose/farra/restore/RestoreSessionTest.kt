package com.thedonmoose.farra.restore

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreSessionTest {
    private val activityCalls = mutableListOf<String>()
    private val activityHandler: () -> Unit = { activityCalls.add("activity") }
    private val fallbackHandler: (() -> Unit) -> Unit = { onFinished ->
        activityCalls.add("fallback")
        onFinished()
    }

    @After
    fun tearDown() {
        RestoreSession.unregister(activityHandler)
        RestoreSession.unregisterFallback(fallbackHandler)
    }

    @Test
    fun activityHandlerWinsOverFallback() {
        RestoreSession.register(activityHandler)
        RestoreSession.registerFallback(fallbackHandler)

        assertEquals(RestoreSession.QuitRoute.ACTIVITY, RestoreSession.requestQuit())
        assertEquals(listOf("activity"), activityCalls)
    }

    @Test
    fun fallbackRunsAndReportsFinishWhenActivityAbsent() {
        RestoreSession.registerFallback(fallbackHandler)
        var finished = 0

        assertEquals(RestoreSession.QuitRoute.FALLBACK, RestoreSession.requestQuit { finished++ })
        assertEquals(listOf("fallback"), activityCalls)
        assertEquals(1, finished)
    }

    @Test
    fun noopWhenNothingRegistered() {
        assertEquals(RestoreSession.QuitRoute.NONE, RestoreSession.requestQuit())
        assertEquals(emptyList<String>(), activityCalls)
    }

    @Test
    fun unregisterOnlyClearsMatchingHandler() {
        RestoreSession.register(activityHandler)
        RestoreSession.unregister {}

        assertEquals(RestoreSession.QuitRoute.ACTIVITY, RestoreSession.requestQuit())
    }
}
