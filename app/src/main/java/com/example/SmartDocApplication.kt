package com.example

import android.app.Application
import com.example.core.LocalCrashLogger

class SmartDocApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        LocalCrashLogger.install(this)
    }
}
