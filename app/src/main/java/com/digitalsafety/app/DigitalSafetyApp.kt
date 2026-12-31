package com.digitalsafety.app

import android.app.Application
import com.digitalsafety.app.core.di.AppContainer

/**
 * Application class — initializes the DI container.
 *
 * Kept minimal: no heavy initialization on app start.
 * The AppContainer creates dependencies lazily.
 */
class DigitalSafetyApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
