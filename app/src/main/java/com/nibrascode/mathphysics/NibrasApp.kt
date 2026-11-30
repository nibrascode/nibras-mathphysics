package com.nibrascode.mathphysics

import android.app.Application
import com.nibrascode.mathphysics.data.AppContainer

class NibrasApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
