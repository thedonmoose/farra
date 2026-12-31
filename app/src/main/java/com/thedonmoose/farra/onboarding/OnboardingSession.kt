package com.thedonmoose.farra.onboarding

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal object OnboardingSession {
    private val mutableState = MutableStateFlow<OnboardingState?>(null)
    private val quitHandlers = linkedSetOf<() -> Unit>()

    val state: StateFlow<OnboardingState?> = mutableState.asStateFlow()

    var previewDisplayId: Int? = null

    fun start(initial: OnboardingState) {
        mutableState.compareAndSet(null, initial)
    }

    fun update(transform: (OnboardingState) -> OnboardingState) {
        mutableState.update { it?.let(transform) }
    }

    fun end() {
        mutableState.value = null
    }

    fun registerQuit(handler: () -> Unit) {
        quitHandlers.add(handler)
    }

    fun unregisterQuit(handler: () -> Unit) {
        quitHandlers.remove(handler)
    }

    fun requestQuit() {
        quitHandlers.toList().forEach { it() }
    }

    fun resetForTest() {
        end()
        quitHandlers.clear()
        previewDisplayId = null
    }
}
