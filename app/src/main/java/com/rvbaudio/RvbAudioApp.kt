package com.rvbaudio

import android.app.Application
import com.rvbaudio.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RvbAudioApp : Application() {

    lateinit var appContainer: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(applicationContext)
        appScope.launch {
            appContainer.taskRecoveryCoordinator.recoverOnStartup()
        }
    }
}
