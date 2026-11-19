package com.sabbeh.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SabbehApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLocale.apply(this)
    }
}
