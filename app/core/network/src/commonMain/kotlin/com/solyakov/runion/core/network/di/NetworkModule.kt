package com.solyakov.runion.core.network.di

import com.solyakov.runion.core.network.HttpClientFactory
import com.solyakov.runion.core.network.MessengerRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import org.koin.dsl.module

val networkModule = module {
    single { MessengerRepository(get()) }
    single<HttpClient> {
        HttpClientFactory.create(
            engine = get<HttpClientEngine>(),
            baseUrl = getProperty("runion.baseUrl", "http://localhost:8080/")
        )
    }
}
