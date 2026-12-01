package com.thedonmoose.farra.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.thedonmoose.farra.BuildConfig
import com.thedonmoose.farra.IFarraService
import com.thedonmoose.farra.service.FarraUserService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean

class ShizukuServiceController(
    private val context: Context,
) {
    private val mutableState = MutableStateFlow<ShizukuState>(ShizukuState.WaitingForBinder)
    val state: StateFlow<ShizukuState> = mutableState.asStateFlow()

    private val isStarted = AtomicBoolean(false)
    private val isBindRequested = AtomicBoolean(false)
    @Volatile
    private var service: IFarraService? = null
    private val uhidBridge = UhidCommandBridge(mutableState)

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, FarraUserService::class.java.name),
    )
        .daemon(false)
        .processNameSuffix(PROCESS_SUFFIX)
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        evaluateBinderState(autoBind = true)
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        isBindRequested.set(false)
        uhidBridge.detach()
        mutableState.value = unavailableState()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode != PERMISSION_REQUEST_CODE) return@OnRequestPermissionResultListener
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                bindService()
            } else {
                val permanentlyDenied = runCatching {
                    Shizuku.shouldShowRequestPermissionRationale()
                }.getOrDefault(false)
                mutableState.value = ShizukuState.PermissionRequired(permanentlyDenied)
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || !binder.pingBinder()) {
                failBinding("Received invalid UserService binder")
                return
            }

            val farraService = IFarraService.Stub.asInterface(binder)
            service = farraService
            val version = runCatching { Shizuku.getVersion() }.getOrDefault(0)
            uhidBridge.onConnected(
                service = farraService,
                shizukuVersion = version,
                onBindingFailed = { message ->
                    if (service === farraService) {
                        failBinding(message)
                    }
                },
            )
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            val wasActive = isBindRequested.getAndSet(false) || service != null
            service = null
            uhidBridge.detach()
            if (!wasActive) return
            mutableState.value = if (Shizuku.pingBinder()) {
                ShizukuState.Disconnected
            } else {
                unavailableState()
            }
        }
    }

    fun start() {
        if (!isStarted.compareAndSet(false, true)) return
        mutableState.value = unavailableState()
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
    }

    fun refresh() {
        evaluateBinderState(autoBind = true)
    }

    fun requestPermission() {
        if (!Shizuku.pingBinder()) {
            mutableState.value = unavailableState()
            return
        }
        if (Shizuku.isPreV11()) {
            mutableState.value = ShizukuState.UnsupportedVersion(Shizuku.getVersion())
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindService()
            return
        }
        try {
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
        } catch (e: RuntimeException) {
            mutableState.value = ShizukuState.Error(e.message ?: "Failed to request permission")
        }
    }

    fun connect() {
        evaluateBinderState(autoBind = true)
    }

    fun disconnect() {
        val wasBound = isBindRequested.getAndSet(false) || service != null
        service = null
        uhidBridge.detach { unbindBinder(wasBound) }
        if (Shizuku.pingBinder()) {
            mutableState.value = ShizukuState.Disconnected
        } else {
            mutableState.value = unavailableState()
        }
    }

    fun release() {
        if (isStarted.compareAndSet(true, false)) {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
        val wasBound = isBindRequested.getAndSet(false) || service != null
        service = null
        uhidBridge.release { unbindBinder(wasBound) }
    }

    fun close() = release()

    fun ensureUhidDevices() = uhidBridge.ensureUhidDevices()

    fun destroyUhidDevices() = uhidBridge.destroyUhidDevices()

    fun moveCursor(dx: Int, dy: Int) = uhidBridge.moveCursor(dx, dy)

    fun sweepCursor() = uhidBridge.sweepCursor()

    fun clickButton(buttonMask: Int) = uhidBridge.clickButton(buttonMask)

    fun setLeftButtonHeld(held: Boolean) = uhidBridge.setLeftButtonHeld(held)

    fun scroll(vertical: Int, horizontal: Int) = uhidBridge.scroll(vertical, horizontal)

    fun tapKey(usageCode: Int, shift: Boolean = false) = uhidBridge.tapKey(usageCode, shift)

    fun typeText(text: String) = uhidBridge.typeText(text)

    fun releaseAll() = uhidBridge.releaseAll()

    private fun evaluateBinderState(autoBind: Boolean) {
        if (!Shizuku.pingBinder()) {
            mutableState.value = unavailableState()
            return
        }
        if (Shizuku.isPreV11()) {
            mutableState.value = ShizukuState.UnsupportedVersion(Shizuku.getVersion())
            return
        }

        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: RuntimeException) {
            mutableState.value = ShizukuState.Error(e.message ?: "Failed to check Shizuku permission")
            return
        }

        if (!granted) {
            val permanentlyDenied = runCatching {
                Shizuku.shouldShowRequestPermissionRationale()
            }.getOrDefault(false)
            mutableState.value = ShizukuState.PermissionRequired(permanentlyDenied)
            return
        }

        if (autoBind) {
            bindService()
        } else {
            mutableState.value = ShizukuState.Disconnected
        }
    }

    private fun bindService() {
        if (service != null) return
        if (!isBindRequested.compareAndSet(false, true)) return
        mutableState.value = ShizukuState.Binding
        uhidBridge.submit {
            if (!isBindRequested.get() || service != null) return@submit
            try {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
            } catch (e: RuntimeException) {
                isBindRequested.set(false)
                mutableState.value = ShizukuState.Error(e.message ?: "Failed to bind UserService")
            }
        }
    }

    private fun failBinding(message: String) {
        mutableState.value = ShizukuState.Error(message)
        val wasBound = isBindRequested.getAndSet(false) || service != null
        service = null
        uhidBridge.detach { unbindBinder(wasBound) }
    }

    private fun unbindBinder(wasBound: Boolean) {
        if (!wasBound) return
        runCatching {
            if (Shizuku.pingBinder()) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        }
    }

    private fun unavailableState(): ShizukuState =
        if (isShizukuInstalled()) ShizukuState.WaitingForBinder else ShizukuState.NotInstalled

    private fun isShizukuInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(
            SHIZUKU_PACKAGE,
            PackageManager.PackageInfoFlags.of(0),
        )
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val PROCESS_SUFFIX = "uhid"
        const val PERMISSION_REQUEST_CODE = 1001
    }
}
