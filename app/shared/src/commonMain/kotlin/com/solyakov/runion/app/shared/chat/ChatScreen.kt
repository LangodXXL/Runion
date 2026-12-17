package com.solyakov.runion.app.shared.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solyakov.runion.core.network.HistoryItem
import com.solyakov.runion.protocol.account.User
import com.solyakov.runion.protocol.chat.*
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun ChatScreen(contact: User?, exit: () -> Unit, model: ChatViewModel = koinViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.refresh() }
    DisposableEffect(model) { onDispose { model.back() } }
    Column(Modifier.fillMaxSize().safeContentPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton({ if (state.room == null) exit() else model.back() }) { Text("Назад") }
            Text(if (state.room == null) "Секретные чаты" else "Переписка", style = MaterialTheme.typography.titleLarge)
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.busy) {
            val progress = state.progress
            if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            TextButton(model::cancel) { Text("Отмена") }
        }
        state.receiveProgress?.let { progress ->
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            TextButton(model::disconnect) { Text("Приостановить получение") }
        }
        val room = state.room
        if (room == null) {
            if (contact != null) {
                var algorithm by remember { mutableStateOf(Algorithm.MAGENTA) }
                var mode by remember { mutableStateOf(Mode.CTR) }
                var padding by remember { mutableStateOf(Padding.PKCS7) }
                Menu("Алгоритм", algorithm, Algorithm.entries) { algorithm = it }
                Menu("Режим", mode, Mode.entries) { mode = it }
                Menu("Дополнение", padding, Padding.entries) { padding = it }
                Button({ model.create(contact.id, RoomOptions(algorithm, mode, padding)) },
                    enabled = !state.busy) { Text("Создать чат с ${contact.username}") }
            }
            TextButton(model::refresh, enabled = !state.busy) { Text("Обновить список") }
            LazyColumn {
                items(state.rooms, key = { it.id }) { item ->
                    val peer = if (item.creatorId == model.userId) item.contactId else item.creatorId
                    TextButton({ model.select(item) }) { Text("Собеседник $peer · ${item.options.algorithm}") }
                }
            }
        } else {
            Row {
                TextButton(model::connect, enabled = !state.connected) { Text("Подключиться") }
                TextButton(model::disconnect, enabled = state.connected) { Text("Отключиться") }
                TextButton(model::closeRoom, enabled = !state.busy) { Text("Закрыть чат") }
            }
            Text(if (state.ready) "Собеседник подключён" else "Ожидаем подключения")
            Messages(state, model, Modifier.weight(1f))
            var text by remember(room.id) { mutableStateOf("") }
            val picker = rememberFilePickerLauncher { file -> file?.let(model::sendFile) }
            OutlinedTextField(text, { text = it }, label = { Text("Сообщение") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    model.send(text)
                    text = ""
                }, enabled = state.ready && !state.busy && text.isNotBlank()) { Text("Отправить") }
                OutlinedButton({ picker.launch() }, enabled = state.ready && !state.busy) { Text("Выбрать файл") }
            }
        }
    }
}

@Composable
private fun Messages(state: ChatState, model: ChatViewModel, modifier: Modifier) {
    var saving by remember { mutableStateOf<HistoryItem?>(null) }
    val saver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { target ->
        val item = saving
        saving = null
        if (target != null && item != null) model.save(item, target)
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.history, key = { "${it.mine}/${it.id}" }) { item ->
            Column {
                Text(if (item.mine) "Вы" else "Собеседник", style = MaterialTheme.typography.labelMedium)
                val text = item.text
                if (text != null) Text(text)
                else {
                    if (item.name.substringAfterLast('.').lowercase() in listOf("png", "jpg", "jpeg", "webp")) {
                        val image by produceState<ImageBitmap?>(null, item.id) {
                            value = withContext(Dispatchers.Default) {
                                model.preview(item)?.let { bytes -> runCatching { bytes.decodeToImageBitmap() }.getOrNull() }
                            }
                        }
                        image?.let { Image(it, item.name, Modifier.heightIn(max = 160.dp)) }
                    }
                    TextButton({
                        saving = item
                        saver.launch(item.name)
                    }, enabled = !state.busy) { Text("Сохранить ${item.name}") }
                }
            }
        }
    }
}

@Composable
private fun <T> Menu(label: String, current: T, values: List<T>, select: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ open = true }) { Text("$label · $current") }
        DropdownMenu(open, { open = false }) {
            for (value in values) DropdownMenuItem({ Text(value.toString()) }, {
                select(value)
                open = false
            })
        }
    }
}
