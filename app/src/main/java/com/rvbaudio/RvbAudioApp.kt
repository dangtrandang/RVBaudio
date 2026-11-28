package com.rvbaudio

import android.app.Application
import com.rvbaudio.app.di.AppContainer

class RvbAudioApp : Application() {

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(applicationContext)
    }
}
