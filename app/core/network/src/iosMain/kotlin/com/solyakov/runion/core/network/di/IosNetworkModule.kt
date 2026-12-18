package com.solyakov.runion.core.network.di

import com.solyakov.runion.core.network.History
import platform.Foundation.NSHomeDirectory
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import org.koin.dsl.module

val iosNetworkModule = module {
    single { History(NSHomeDirectory() + "/Library/runion.db") }
    single<HttpClientEngine> {
        Darwin.create()
    }
}
