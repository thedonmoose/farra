package com.thedonmoose.farra

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.thedonmoose.farra.shizuku.ShizukuServiceController
import com.thedonmoose.farra.shizuku.ShizukuState
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val shizukuController = ShizukuServiceController(application).apply { start() }

    val state: StateFlow<ShizukuState> = shizukuController.state

    fun requestPermission() = shizukuController.requestPermission()

    fun connect() = shizukuController.connect()

    fun disconnect() = shizukuController.disconnect()

    fun refresh() = shizukuController.refresh()

    override fun onCleared() {
        shizukuController.close()
    }
}
