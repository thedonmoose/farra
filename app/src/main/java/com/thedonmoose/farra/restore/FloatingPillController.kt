package com.thedonmoose.farra.restore

import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.WindowManager
import com.thedonmoose.farra.LaunchActivity

internal class FloatingPillController(context: Context) {
    private val appContext = context.applicationContext
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var placement = PillPlacement()
    private var pill: PullTabWindow? = null
    private var windowContext: Context? = null
    private var targetDisplayId = Display.DEFAULT_DISPLAY

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit

        override fun onDisplayRemoved(displayId: Int) {
            if (displayId == targetDisplayId) dismiss()
        }

        override fun onDisplayChanged(displayId: Int) {
            if (displayId == targetDisplayId) refitToDisplay()
        }
    }

    private val configurationCallbacks = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) = refitToDisplay()

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = Unit
    }

    fun show(displayId: Int) {
        dismiss()
        val display = displayManager.getDisplay(displayId)
            ?: displayManager.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return
        val overlayContext = appContext
            .createDisplayContext(display)
            .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        val window = PullTabWindow(overlayContext, placement, ::perform)
        if (!window.attach()) return
        targetDisplayId = display.displayId
        pill = window
        windowContext = overlayContext
        overlayContext.registerComponentCallbacks(configurationCallbacks)
        displayManager.registerDisplayListener(displayListener, handler)
    }

    fun dismiss() {
        val window = pill ?: return
        pill = null
        placement = window.placement
        displayManager.unregisterDisplayListener(displayListener)
        windowContext?.unregisterComponentCallbacks(configurationCallbacks)
        windowContext = null
        window.detach()
    }

    private fun refitToDisplay() {
        val window = pill ?: return
        val fits = runCatching { window.matchesDisplay() }.getOrDefault(true)
        if (!fits) show(targetDisplayId)
    }

    private fun perform(action: PullTabAction) = when (action) {
        PullTabAction.RESTORE -> restore()
        PullTabAction.QUIT -> quit()
    }

    private fun restore() {
        val intent = Intent(appContext, LaunchActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            appContext.startActivity(intent)
        } catch (_: RuntimeException) {
            dismiss()
        }
    }

    private fun quit() {
        appContext.sendBroadcast(
            Intent(appContext, FarraActionReceiver::class.java)
                .setAction(FarraActionReceiver.ACTION_QUIT)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
    }
}
