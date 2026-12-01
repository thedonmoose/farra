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
import kotlinx.coroutines.flow.update
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean

internal interface ShizukuGateway {
    fun start()

    fun stop()

    fun refresh()

    fun connect()

    fun disconnect()

    fun requestPermission()
}

internal class ShizukuServiceController(
    private val context: Context,
    private val mutableState: MutableStateFlow<BackendUiState>,
    private val uhidBridge: UhidCommandBridge,
    private val stateLock: Any,
) : ShizukuGateway {
    private val isStarted = AtomicBoolean(false)
    private var isBindRequested = false
    private var service: IFarraService? = null

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, FarraUserService::class.java.name),
    )
        .daemon(false)
        .processNameSuffix(PROCESS_SUFFIX)
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        if (!isStarted.get()) return@OnBinderReceivedListener
        evaluateBinderState(autoBind = true)
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        synchronized(stateLock) {
            if (!isStarted.get()) return@synchronized
            service = null
            isBindRequested = false
            uhidBridge.detach()
            setConnectionLocked(unavailableState())
        }
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode != PERMISSION_REQUEST_CODE || !isStarted.get()) {
                return@OnRequestPermissionResultListener
            }
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                bindService()
            } else {
                val permanentlyDenied = runCatching {
                    Shizuku.shouldShowRequestPermissionRationale()
                }.getOrDefault(false)
                synchronized(stateLock) {
                    if (!isStarted.get()) return@synchronized
                    setConnectionLocked(ConnectionState.PermissionRequired(permanentlyDenied))
                }
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (!isStarted.get()) {
                unbindBinder(wasBound = true)
                return
            }
            if (binder == null || !binder.pingBinder()) {
                failBinding("Received invalid UserService binder", expectedService = null)
                return
            }

            val farraService = IFarraService.Stub.asInterface(binder)
            val version = runCatching { Shizuku.getVersion() }.getOrDefault(0)
            synchronized(stateLock) {
                if (!isStarted.get()) {
                    unbindBinder(wasBound = true)
                    return
                }
                service = farraService
                isBindRequested = false
                val backend = ShizukuHidBackend(farraService)
                uhidBridge.onConnected(
                    backend = backend,
                    backendKind = ActiveBackend.SHIZUKU,
                    resolveIdentity = {
                        BackendIdentity(
                            uid = farraService.uid,
                            pid = farraService.pid,
                            shizukuVersion = version,
                        )
                    },
                    isBackendActive = { isStarted.get() && service === farraService },
                    onConnectionFailed = { message ->
                        failBinding(message, expectedService = farraService)
                    },
                )
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            val shouldUpdateState = synchronized(stateLock) {
                if (!isStarted.get()) return@synchronized false
                val wasActive = isBindRequested || service != null
                isBindRequested = false
                service = null
                uhidBridge.detach()
                wasActive
            }
            if (!shouldUpdateState) return
            val nextState = if (Shizuku.pingBinder()) {
                ConnectionState.Disconnected(ActiveBackend.SHIZUKU)
            } else {
                unavailableState()
            }
            synchronized(stateLock) {
                if (isStarted.get() && service == null && !isBindRequested) {
                    setConnectionLocked(nextState)
                }
            }
        }
    }

    override fun start() {
        if (!isStarted.compareAndSet(false, true)) return
        synchronized(stateLock) {
            setConnectionLocked(unavailableState())
        }
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
    }

    override fun stop() {
        if (!isStarted.compareAndSet(true, false)) return
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        synchronized(stateLock) {
            val wasBound = isBindRequested || service != null
            isBindRequested = false
            service = null
            uhidBridge.detach { unbindBinder(wasBound) }
        }
    }

    override fun refresh() {
        if (!isStarted.get()) return
        evaluateBinderState(autoBind = true)
    }

    override fun requestPermission() {
        if (!isStarted.get()) return
        if (!Shizuku.pingBinder()) {
            setUnavailableIfDisconnected()
            return
        }
        if (Shizuku.isPreV11()) {
            val version = Shizuku.getVersion()
            synchronized(stateLock) {
                if (!isStarted.get()) return
                setConnectionLocked(ConnectionState.UnsupportedVersion(version))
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
                if (!isStarted.get()) return
                setConnectionLocked(ConnectionState.Error(e.message ?: "Failed to request permission"))
            }
        }
    }

    override fun connect() {
        if (!isStarted.get()) return
        evaluateBinderState(autoBind = true)
    }

    override fun disconnect() {
        if (!isStarted.get()) return
        val nextState = if (Shizuku.pingBinder()) {
            ConnectionState.Disconnected(ActiveBackend.SHIZUKU)
        } else {
            unavailableState()
        }
        synchronized(stateLock) {
            if (!isStarted.get()) return
            val wasBound = isBindRequested || service != null
            isBindRequested = false
            service = null
            uhidBridge.detach { unbindBinder(wasBound) }
            setConnectionLocked(nextState)
        }
    }

    private fun evaluateBinderState(autoBind: Boolean) {
        if (!isStarted.get()) return
        if (!Shizuku.pingBinder()) {
            setUnavailableIfDisconnected()
            return
        }
        if (Shizuku.isPreV11()) {
            val version = Shizuku.getVersion()
            synchronized(stateLock) {
                if (!isStarted.get()) return
                service = null
                isBindRequested = false
                uhidBridge.detach()
                setConnectionLocked(ConnectionState.UnsupportedVersion(version))
            }
            return
        }

        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: RuntimeException) {
            synchronized(stateLock) {
                if (!isStarted.get()) return
                setConnectionLocked(ConnectionState.Error(e.message ?: "Failed to check Shizuku permission"))
            }
            return
        }

        if (!granted) {
            val permanentlyDenied = runCatching {
                Shizuku.shouldShowRequestPermissionRationale()
            }.getOrDefault(false)
            synchronized(stateLock) {
                if (!isStarted.get()) return
                service = null
                isBindRequested = false
                uhidBridge.detach()
                setConnectionLocked(ConnectionState.PermissionRequired(permanentlyDenied))
            }
            return
        }

        if (autoBind) {
            bindService()
        } else {
            synchronized(stateLock) {
                if (isStarted.get() && service == null && !isBindRequested) {
                    setConnectionLocked(ConnectionState.Disconnected(ActiveBackend.SHIZUKU))
                }
            }
        }
    }

    private fun bindService() {
        val shouldSubmit = synchronized(stateLock) {
            if (!isStarted.get() || service != null || isBindRequested) {
                false
            } else {
                isBindRequested = true
                setConnectionLocked(ConnectionState.Binding)
                true
            }
        }
        if (!shouldSubmit) return

        uhidBridge.submit {
            val readyToBind = synchronized(stateLock) {
                isStarted.get() && isBindRequested && service == null
            }
            if (!readyToBind) return@submit
            try {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
            } catch (e: RuntimeException) {
                synchronized(stateLock) {
                    if (isStarted.get() && isBindRequested && service == null) {
                        isBindRequested = false
                        setConnectionLocked(ConnectionState.Error(e.message ?: "Failed to bind UserService"))
                    }
                }
            }
        }
    }

    private fun failBinding(message: String, expectedService: IFarraService?) {
        synchronized(stateLock) {
            if (!isStarted.get()) return
            if (expectedService != null && service !== expectedService) {
                return
            }
            val wasBound = isBindRequested || service != null
            isBindRequested = false
            service = null
            uhidBridge.detach { unbindBinder(wasBound) }
            setConnectionLocked(ConnectionState.Error(message))
        }
    }

    private fun setUnavailableIfDisconnected() {
        val nextState = unavailableState()
        synchronized(stateLock) {
            if (!isStarted.get()) return
            service = null
            isBindRequested = false
            uhidBridge.detach()
            setConnectionLocked(nextState)
        }
    }

    private fun setConnectionLocked(connection: ConnectionState) {
        mutableState.update { it.copy(connection = connection) }
    }

    private fun unbindBinder(wasBound: Boolean) {
        if (!wasBound) return
        runCatching {
            if (Shizuku.pingBinder()) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        }
    }

    private fun unavailableState(): ConnectionState =
        if (isShizukuInstalled()) ConnectionState.WaitingForBinder else ConnectionState.NotInstalled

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
