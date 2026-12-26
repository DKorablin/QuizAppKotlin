package com.dkorablin.quizapp.ui.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.repository.UserRepository
import com.dkorablin.quizapp.data.repository.UserSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Состояние списка пользователей. */
data class UsersState(val isLoading: Boolean = true, val loadFailed: Boolean = false, val users: List<UserSummary> = emptyList())

/** ViewModel списка пользователей. */
class UsersViewModel(private val repository: UserRepository) : ViewModel() {
    private val _state = MutableStateFlow(UsersState())
    private var loadJob: Job? = null

    /** Состояние экрана. */
    val state: StateFlow<UsersState> = _state.asStateFlow()

    init {
        load()
    }

    /** Загружает список. Вызывается и кнопкой "Повторить" после ошибки. */
    fun load() {
        loadJob?.cancel()
        _state.value = UsersState()
        loadJob = viewModelScope.launch {
            repository.observeAll()
                .catch { _state.value = UsersState(isLoading = false, loadFailed = true) }
                .collect { _state.value = UsersState(isLoading = false, users = it) }
        }
    }

    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { UsersViewModel(appContainer.userRepository) }
        }
    }
}
