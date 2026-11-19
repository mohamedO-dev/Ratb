package com.sabbeh.app

import android.app.Application
import android.content.pm.ApplicationInfo
import com.sabbeh.domain.content.BundledContentSeeder
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class SabbehApplication : Application() {
    @Inject
    lateinit var bundledContentSeeder: BundledContentSeeder

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppLocale.apply(this)
        if (isDebuggable()) {
            applicationScope.launch {
                bundledContentSeeder.seedIfNeeded()
            }
        }
    }

    private fun isDebuggable(): Boolean =
        applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
}
