package com.thedonmoose.farra.restore

object RestoreSession {
    enum class QuitRoute { ACTIVITY, FALLBACK, NONE }

    @Volatile
    private var quitHandler: (() -> Unit)? = null

    @Volatile
    private var fallbackHandler: ((onFinished: () -> Unit) -> Unit)? = null

    fun register(handler: () -> Unit) {
        quitHandler = handler
    }

    fun unregister(handler: () -> Unit) {
        if (quitHandler === handler) quitHandler = null
    }

    fun registerFallback(handler: (onFinished: () -> Unit) -> Unit) {
        fallbackHandler = handler
    }

    fun unregisterFallback(handler: (onFinished: () -> Unit) -> Unit) {
        if (fallbackHandler === handler) fallbackHandler = null
    }

    fun requestQuit(onFallbackFinished: () -> Unit = {}): QuitRoute {
        quitHandler?.let {
            it()
            return QuitRoute.ACTIVITY
        }
        fallbackHandler?.let {
            it(onFallbackFinished)
            return QuitRoute.FALLBACK
        }
        return QuitRoute.NONE
    }
}
