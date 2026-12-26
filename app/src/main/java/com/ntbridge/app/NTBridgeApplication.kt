package com.ntbridge.app

import android.app.Application
import com.ntbridge.app.core.AppContainer

class NTBridgeApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
