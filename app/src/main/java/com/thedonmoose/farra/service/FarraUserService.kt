package com.thedonmoose.farra.service

import android.content.Context
import android.os.RemoteException
import android.system.Os
import androidx.annotation.Keep
import com.thedonmoose.farra.ICapsLockListener
import com.thedonmoose.farra.IFarraService
import com.thedonmoose.farra.uhid.CapsLockListener
import com.thedonmoose.farra.uhid.UhidManager
import kotlin.system.exitProcess

class FarraUserService : IFarraService.Stub {

    private val uhidManager: UhidManager
    private val capsListenerLock = Any()
    private var activeCapsForwarder: CapsLockListener? = null

    @Keep
    constructor() : this(UhidManager())

    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : this(UhidManager())

    internal constructor(uhidManager: UhidManager) {
        this.uhidManager = uhidManager
    }

    override fun destroy() {
        shutdown()
    }

    override fun exit() {
        shutdown()
    }

    override fun getUid(): Int = Os.getuid()

    override fun getPid(): Int = Os.getpid()

    override fun ensureUhidDevices(): String? = uhidManager.ensureDevices()

    override fun destroyUhidDevices() {
        uhidManager.destroyDevices()
    }

    override fun isUhidReady(): Boolean = uhidManager.isReady()

    override fun move(dx: Int, dy: Int) {
        uhidManager.move(dx, dy)
    }

    override fun button(buttonMask: Int, down: Boolean) {
        uhidManager.button(buttonMask, down)
    }

    override fun scroll(vertical: Int, horizontal: Int) {
        uhidManager.scroll(vertical, horizontal)
    }

    override fun key(usageCode: Int, down: Boolean) {
        uhidManager.key(usageCode, down)
    }

    override fun releaseAll() {
        uhidManager.releaseAll()
    }

    override fun setCapsLockListener(listener: ICapsLockListener?) {
        synchronized(capsListenerLock) {
            val forwarder = listener?.let(::capsForwarderFor)
            activeCapsForwarder = forwarder
            uhidManager.setCapsLockListener(forwarder)
        }
    }

    private fun capsForwarderFor(remote: ICapsLockListener): CapsLockListener {
        lateinit var forwarder: CapsLockListener
        forwarder = { on ->
            try {
                remote.onCapsLock(on)
            } catch (_: RemoteException) {
                synchronized(capsListenerLock) {
                    if (activeCapsForwarder === forwarder) {
                        activeCapsForwarder = null
                        uhidManager.setCapsLockListener(null)
                    }
                }
            }
        }
        return forwarder
    }

    private fun shutdown() {
        try {
            uhidManager.destroyDevices()
        } finally {
            exitProcess(0)
        }
    }
}
