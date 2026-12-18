package com.solyakov.runion.app.shared.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solyakov.runion.core.network.MessengerRepository
import com.solyakov.runion.protocol.account.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class AccountState(
    val contacts: List<User> = emptyList(),
    val incoming: List<User> = emptyList(),
    val outgoing: List<User> = emptyList(),
    val found: List<User> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
)

internal class AccountViewModel(private val repository: MessengerRepository) : ViewModel() {
    val session = repository.session
    private val current = MutableStateFlow(AccountState())
    val state = current.asStateFlow()

    fun authenticate(name: String, password: String, register: Boolean) = act {
        if (register) repository.register(name, password) else repository.login(name, password)
        refresh()
    }

    fun search(name: String) = act {
        current.value = current.value.copy(found = repository.search(name.trim()))
    }

    fun invite(id: Long) = act { repository.invite(id); refresh() }
    fun accept(id: Long) = act { repository.accept(id); refresh() }
    fun reject(id: Long) = act { repository.reject(id); refresh() }
    fun remove(id: Long) = act { repository.remove(id); refresh() }
    fun reload() = act { refresh() }

    fun logout() {
        repository.logout()
        current.value = AccountState()
    }

    private suspend fun refresh() {
        val contacts = repository.contacts()
        val requests = repository.requests()
        current.value = current.value.copy(contacts = contacts, incoming = requests.incoming, outgoing = requests.outgoing)
    }

    private fun act(block: suspend () -> Unit) {
        if (current.value.loading) return
        current.value = current.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                current.value = current.value.copy(error = error.message ?: "Не удалось выполнить запрос")
            } finally {
                current.value = current.value.copy(loading = false)
            }
        }
    }
}
