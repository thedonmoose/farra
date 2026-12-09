package com.thedonmoose.farra.restore

object RestoreSession {
    @Volatile
    private var quitHandler: (() -> Unit)? = null

    fun register(handler: () -> Unit) {
        quitHandler = handler
    }

    fun unregister(handler: () -> Unit) {
        if (quitHandler === handler) quitHandler = null
    }

    fun requestQuit() {
        quitHandler?.invoke()
    }
}
