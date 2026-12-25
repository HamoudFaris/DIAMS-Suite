package com.dianet.networkprint

import android.app.Application
import com.dianet.networkprint.runtime.DiaRuntime

class DiaUmsApp : Application() {
    lateinit var runtime: DiaRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        runtime = DiaRuntime(this)
    }
}
