package com.thedonmoose.farra.service

import android.content.Context
import android.system.Os
import androidx.annotation.Keep
import com.thedonmoose.farra.IFarraService
import kotlin.system.exitProcess

class FarraUserService : IFarraService.Stub {

    @Keep
    constructor()

    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context)

    override fun destroy() {
        exitProcess(0)
    }

    override fun exit() {
        destroy()
    }

    override fun getUid(): Int = Os.getuid()

    override fun getPid(): Int = Os.getpid()
}
