package com.nsline22.UniStart

import android.app.Application

class UniStartApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // AppCompat reads the night mode before the first activity is created.
        ThemeManager.applyNightMode(this)
        Sounds.warmUp(this)
    }
}
