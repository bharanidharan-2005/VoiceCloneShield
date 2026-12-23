package com.voxaegis.app

import android.app.Application
import com.voxaegis.app.core.notifications.SecurityAlertManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class VoxAegisApplication : Application() {

    @Inject lateinit var alertManager: SecurityAlertManager

    override fun onCreate() {
        super.onCreate()
        alertManager.ensureChannelsRegistered()
    }
}
