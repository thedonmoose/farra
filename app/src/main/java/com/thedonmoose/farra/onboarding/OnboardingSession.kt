package com.thedonmoose.farra.onboarding

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal object OnboardingSession {
    private val mutableState = MutableStateFlow<OnboardingState?>(null)
    private val quitHandlers = linkedSetOf<() -> Unit>()
    private val closePreviewHandlers = linkedSetOf<() -> Unit>()

    val state: StateFlow<OnboardingState?> = mutableState.asStateFlow()

    var requestedPreviewDisplayId: Int? = null

    var previewDisplayId: Int? = null
        set(value) {
            field = value
            if (value == requestedPreviewDisplayId) requestedPreviewDisplayId = null
        }

    fun start(initial: OnboardingState) {
        mutableState.compareAndSet(null, initial)
    }

    fun update(transform: (OnboardingState) -> OnboardingState) {
        mutableState.update { it?.let(transform) }
    }

    fun end() {
        mutableState.value = null
        requestedPreviewDisplayId = null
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

    fun registerClosePreview(handler: () -> Unit) {
        closePreviewHandlers.add(handler)
    }

    fun unregisterClosePreview(handler: () -> Unit) {
        closePreviewHandlers.remove(handler)
    }

    fun requestClosePreview() {
        closePreviewHandlers.toList().forEach { it() }
    }

    fun resetForTest() {
        end()
        quitHandlers.clear()
        closePreviewHandlers.clear()
        previewDisplayId = null
    }
}
