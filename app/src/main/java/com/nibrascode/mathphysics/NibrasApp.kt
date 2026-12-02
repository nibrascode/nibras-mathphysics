package com.nibrascode.mathphysics

import android.app.Application
import com.nibrascode.mathphysics.data.AppContainer
import com.nibrascode.mathphysics.privacy.CrashGuard

class NibrasApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashGuard.install(this)
        container = AppContainer(this)
    }
}
