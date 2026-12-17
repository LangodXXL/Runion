package com.solyakov.runion.app.shared.di

import com.solyakov.runion.core.network.di.iosNetworkModule

fun startRunionIos() {
    initKoin{
        modules(iosNetworkModule)
    }
}