package com.solyakov.runion.app.shared.account

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solyakov.runion.protocol.account.User
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun AccountScreen(onChat: ((User?) -> Unit)? = null, model: AccountViewModel = koinViewModel()) {
    val session by model.session.collectAsStateWithLifecycle()
    val state by model.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().safeContentPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val account = session
        if (account == null) {
            var name by remember { mutableStateOf("") }
            var password by remember { mutableStateOf("") }
            Text("Runion", style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(name, { name = it }, label = { Text("Имя пользователя") }, singleLine = true)
            OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val enabled = !state.loading && name.isNotBlank() && password.isNotEmpty()
                Button({ model.authenticate(name, password, false) }, enabled = enabled) { Text("Войти") }
                OutlinedButton({ model.authenticate(name, password, true) }, enabled = enabled) { Text("Регистрация") }
            }
        } else {
            var query by remember { mutableStateOf("") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(account.user.username, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(model::reload, enabled = !state.loading) { Text("Обновить") }
                TextButton(model::logout, enabled = !state.loading) { Text("Выйти") }
            }
            if (onChat != null) OutlinedButton({ onChat(null) }) { Text("Секретные чаты") }
            OutlinedTextField(query, { query = it }, label = { Text("Поиск пользователей") }, singleLine = true)
            Button({ model.search(query) }, enabled = query.isNotBlank() && !state.loading) { Text("Найти") }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(state.found) { user ->
                    UserRow(user) { TextButton({ model.invite(user.id) }, enabled = !state.loading) { Text("Добавить") } }
                }
                item { Text("Входящие заявки", style = MaterialTheme.typography.titleMedium) }
                items(state.incoming) { user ->
                    UserRow(user) {
                        TextButton({ model.accept(user.id) }, enabled = !state.loading) { Text("Принять") }
                        TextButton({ model.reject(user.id) }, enabled = !state.loading) { Text("Отклонить") }
                    }
                }
                item { Text("Исходящие заявки", style = MaterialTheme.typography.titleMedium) }
                items(state.outgoing) { user -> UserRow(user) {} }
                item { Text("Контакты", style = MaterialTheme.typography.titleMedium) }
                items(state.contacts) { user ->
                    UserRow(user) {
                        if (onChat != null) TextButton({ onChat(user) }) { Text("Чат") }
                        TextButton({ model.remove(user.id) }, enabled = !state.loading) { Text("Удалить") }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserRow(user: User, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(user.username, Modifier.weight(1f))
        actions()
    }
}
