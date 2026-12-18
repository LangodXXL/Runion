package com.solyakov.runion.app.shared.di

import android.content.Context
import com.solyakov.runion.core.network.di.androidNetworkModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.module.Module
import org.koin.dsl.includes

fun startRunionAndroid(context: Context) {
    initKoin {
        androidContext(context.applicationContext)
        androidLogger()
        modules(androidNetworkModule)
    }
}
