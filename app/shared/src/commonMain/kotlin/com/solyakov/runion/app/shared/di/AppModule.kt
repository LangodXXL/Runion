package com.solyakov.runion.app.shared.di

import com.solyakov.runion.core.network.di.networkModule
import com.solyakov.runion.app.shared.account.AccountViewModel
import com.solyakov.runion.app.shared.chat.ChatViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

internal val appModule = module {
    includes(networkModule)
    viewModelOf(::AccountViewModel)
    viewModelOf(::ChatViewModel)
}
