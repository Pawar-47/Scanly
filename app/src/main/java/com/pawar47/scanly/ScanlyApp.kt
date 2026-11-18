package com.pawar47.scanly

import android.app.Application
import com.pawar47.scanly.di.AppContainer

class ScanlyApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
