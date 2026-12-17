package com.solyakov.runion

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import com.solyakov.runion.app.shared.account.AccountScreen
import com.solyakov.runion.core.designsystem.RunionTheme

@Composable
fun App() {
    RunionTheme {
        Surface { AccountScreen() }
    }
}
