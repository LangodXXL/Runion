package com.solyakov.runion

import android.app.Application
import com.solyakov.runion.app.shared.di.startRunionAndroid

class RunionApplication: Application() {

    override fun onCreate() {
        super.onCreate()
        startRunionAndroid(this)
    }
}