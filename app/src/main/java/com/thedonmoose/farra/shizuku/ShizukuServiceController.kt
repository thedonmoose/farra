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

    private val stateLock = Any()
    private val isStarted = AtomicBoolean(false)
    private var isBindRequested = false
    private var service: IFarraService? = null
    private val uhidBridge = UhidCommandBridge(mutableState, stateLock = stateLock)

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
        synchronized(stateLock) {
            service = null
            isBindRequested = false
            uhidBridge.detach()
            mutableState.value = unavailableState()
        }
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
                synchronized(stateLock) {
                    mutableState.value = ShizukuState.PermissionRequired(permanentlyDenied)
                }
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || !binder.pingBinder()) {
                failBinding("Received invalid UserService binder", expectedService = null)
                return
            }

            val farraService = IFarraService.Stub.asInterface(binder)
            val version = runCatching { Shizuku.getVersion() }.getOrDefault(0)
            synchronized(stateLock) {
                service = farraService
                isBindRequested = false
                uhidBridge.onConnected(
                    service = farraService,
                    shizukuVersion = version,
                    isServiceActive = { service === farraService },
                    onBindingFailed = { message ->
                        failBinding(message, expectedService = farraService)
                    },
                )
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            val shouldUpdateState = synchronized(stateLock) {
                val wasActive = isBindRequested || service != null
                isBindRequested = false
                service = null
                uhidBridge.detach()
                wasActive
            }
            if (!shouldUpdateState) return
            val nextState = if (Shizuku.pingBinder()) {
                ShizukuState.Disconnected
            } else {
                unavailableState()
            }
            synchronized(stateLock) {
                if (service == null && !isBindRequested) {
                    mutableState.value = nextState
                }
            }
        }
    }

    fun start() {
        if (!isStarted.compareAndSet(false, true)) return
        synchronized(stateLock) {
            mutableState.value = unavailableState()
        }
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
    }

    fun refresh() {
        evaluateBinderState(autoBind = true)
    }

    fun requestPermission() {
        if (!Shizuku.pingBinder()) {
            setUnavailableIfDisconnected()
            return
        }
        if (Shizuku.isPreV11()) {
            val version = Shizuku.getVersion()
            synchronized(stateLock) {
                mutableState.value = ShizukuState.UnsupportedVersion(version)
            }
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindService()
            return
        }
        try {
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
        } catch (e: RuntimeException) {
            synchronized(stateLock) {
                mutableState.value = ShizukuState.Error(e.message ?: "Failed to request permission")
            }
        }
    }

    fun connect() {
        evaluateBinderState(autoBind = true)
    }

    fun disconnect() {
        val nextState = if (Shizuku.pingBinder()) {
            ShizukuState.Disconnected
        } else {
            unavailableState()
        }
        synchronized(stateLock) {
            val wasBound = isBindRequested || service != null
            isBindRequested = false
            service = null
            uhidBridge.detach { unbindBinder(wasBound) }
            mutableState.value = nextState
        }
    }

    fun release() {
        if (isStarted.compareAndSet(true, false)) {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
        synchronized(stateLock) {
            val wasBound = isBindRequested || service != null
            isBindRequested = false
            service = null
            uhidBridge.release { unbindBinder(wasBound) }
        }
    }

    fun close() = release()

    fun ensureUhidDevices() = uhidBridge.ensureUhidDevices()

    fun destroyUhidDevices() = uhidBridge.destroyUhidDevices()

    fun moveCursor(dx: Int, dy: Int) = uhidBridge.moveCursor(dx, dy)

    fun sweepCursor() = uhidBridge.sweepCursor()

    fun clickButton(buttonMask: Int) = uhidBridge.clickButton(buttonMask)

    fun tapClick(buttonMask: Int) = uhidBridge.tapClick(buttonMask)

    fun setButtonHeld(buttonMask: Int, down: Boolean) = uhidBridge.setButtonHeld(buttonMask, down)

    fun setTouchpadDragHeld(held: Boolean) = uhidBridge.setTouchpadDragHeld(held)

    fun setLeftButtonHeld(held: Boolean) = uhidBridge.setLeftButtonHeld(held)

    fun dispatchTouchpadMove(dx: Int, dy: Int) = uhidBridge.dispatchTouchpadMove(dx, dy)

    fun dispatchTouchpadScroll(vertical: Int, horizontal: Int) =
        uhidBridge.dispatchTouchpadScroll(vertical, horizontal)

    fun scroll(vertical: Int, horizontal: Int) = uhidBridge.scroll(vertical, horizontal)

    fun tapKey(usageCode: Int, shift: Boolean = false) = uhidBridge.tapKey(usageCode, shift)

    fun typeText(text: String) = uhidBridge.typeText(text)

    fun releaseAll() = uhidBridge.releaseAll()

    private fun evaluateBinderState(autoBind: Boolean) {
        if (!Shizuku.pingBinder()) {
            setUnavailableIfDisconnected()
            return
        }
        if (Shizuku.isPreV11()) {
            val version = Shizuku.getVersion()
            synchronized(stateLock) {
                service = null
                isBindRequested = false
                uhidBridge.detach()
                mutableState.value = ShizukuState.UnsupportedVersion(version)
            }
            return
        }

        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: RuntimeException) {
            synchronized(stateLock) {
                mutableState.value = ShizukuState.Error(e.message ?: "Failed to check Shizuku permission")
            }
            return
        }

        if (!granted) {
            val permanentlyDenied = runCatching {
                Shizuku.shouldShowRequestPermissionRationale()
            }.getOrDefault(false)
            synchronized(stateLock) {
                service = null
                isBindRequested = false
                uhidBridge.detach()
                mutableState.value = ShizukuState.PermissionRequired(permanentlyDenied)
            }
            return
        }

        if (autoBind) {
            bindService()
        } else {
            synchronized(stateLock) {
                if (service == null && !isBindRequested) {
                    mutableState.value = ShizukuState.Disconnected
                }
            }
        }
    }

    private fun bindService() {
        val shouldSubmit = synchronized(stateLock) {
            if (service != null || isBindRequested) {
                false
            } else {
                isBindRequested = true
                mutableState.value = ShizukuState.Binding
                true
            }
        }
        if (!shouldSubmit) return

        uhidBridge.submit {
            val readyToBind = synchronized(stateLock) {
                isBindRequested && service == null
            }
            if (!readyToBind) return@submit
            try {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
            } catch (e: RuntimeException) {
                synchronized(stateLock) {
                    if (isBindRequested && service == null) {
                        isBindRequested = false
                        mutableState.value = ShizukuState.Error(e.message ?: "Failed to bind UserService")
                    }
                }
            }
        }
    }

    private fun failBinding(message: String, expectedService: IFarraService?) {
        synchronized(stateLock) {
            if (expectedService != null && service !== expectedService) {
                return
            }
            val wasBound = isBindRequested || service != null
            isBindRequested = false
            service = null
            uhidBridge.detach { unbindBinder(wasBound) }
            mutableState.value = ShizukuState.Error(message)
        }
    }

    private fun setUnavailableIfDisconnected() {
        val nextState = unavailableState()
        synchronized(stateLock) {
            service = null
            isBindRequested = false
            uhidBridge.detach()
            mutableState.value = nextState
        }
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
