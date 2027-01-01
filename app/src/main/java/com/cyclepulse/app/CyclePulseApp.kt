package com.cyclepulse.app

import android.app.Application
import org.osmdroid.config.Configuration

class CyclePulseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().load(
            this,
            getSharedPreferences("osmdroid", MODE_PRIVATE)
        )
        Configuration.getInstance().userAgentValue = packageName
    }
}
