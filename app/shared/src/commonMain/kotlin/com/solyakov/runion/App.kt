package com.solyakov.runion

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import com.solyakov.runion.app.shared.account.AccountScreen
import com.solyakov.runion.app.shared.chat.ChatScreen
import com.solyakov.runion.core.designsystem.RunionTheme
import com.solyakov.runion.protocol.account.User

@Composable
fun App() {
    var showChat by remember { mutableStateOf(false) }
    var contact by remember { mutableStateOf<User?>(null) }
    RunionTheme {
        Surface {
            if (showChat) ChatScreen(contact, exit = { showChat = false })
            else AccountScreen(onChat = {
                contact = it
                showChat = true
            })
        }
    }
}
