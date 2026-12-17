package com.solyakov.runion.core.network.di

import com.solyakov.runion.core.network.History
import org.koin.android.ext.koin.androidContext
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.dsl.module

val androidNetworkModule = module {
    single { History(androidContext().getDatabasePath("runion.db").apply { parentFile?.mkdirs() }.absolutePath) }
    single<HttpClientEngine> {
        OkHttp.create()
    }
}
