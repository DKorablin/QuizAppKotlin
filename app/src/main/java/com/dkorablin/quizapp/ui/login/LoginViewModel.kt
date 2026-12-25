package com.dkorablin.quizapp.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.auth.AuthRepository
import com.dkorablin.quizapp.auth.LoginResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Причина, по которой вход не выполнен. */
enum class LoginError {
    /** Не введён логин. */
    EMPTY_LOGIN,

    /** Не введён пароль. */
    EMPTY_PASSWORD,

    /** Логин или пароль не подходят. */
    WRONG_CREDENTIALS,

    /** Учётная запись заблокирована. */
    BLOCKED,

    /** Не удалось прочитать базу. */
    FAILED
}

/** Состояние экрана входа. [isLoading] - идёт проверка пароля. */
data class LoginUiState(val isLoading: Boolean = false, val error: LoginError? = null)

/** ViewModel экрана входа: проверяет учётные данные и запоминает пользователя в [SessionHolder]. */
class LoginViewModel(private val repository: AuthRepository, private val sessionHolder: SessionHolder) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    private val _loggedIn = Channel<Unit>(Channel.BUFFERED)

    /** Состояние экрана. */
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    /** Событие успешного входа: открыть список тестов. */
    val loggedIn: Flow<Unit> = _loggedIn.receiveAsFlow()

    /** Выполняет вход. Пробелы вокруг логина отбрасываются, пароль не изменяется. Повторное нажатие игнорируется. */
    fun login(login: String, password: String) {
        if (_state.value.isLoading) return
        val trimmedLogin = login.trim()
        when {
            trimmedLogin.isEmpty() -> _state.value = LoginUiState(error = LoginError.EMPTY_LOGIN)
            password.isEmpty() -> _state.value = LoginUiState(error = LoginError.EMPTY_PASSWORD)
            else -> {
                _state.value = LoginUiState(isLoading = true)
                viewModelScope.launch { _state.value = LoginUiState(error = check(trimmedLogin, password)) }
            }
        }
    }

    /** Возвращает ошибку или `null`, если вход выполнен. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun check(login: String, password: String): LoginError? = try {
        when (val result = repository.login(login, password)) {
            is LoginResult.Success -> {
                sessionHolder.login(result.user)
                _loggedIn.send(Unit)
                null
            }
            LoginResult.WrongCredentials -> LoginError.WRONG_CREDENTIALS
            LoginResult.Blocked -> LoginError.BLOCKED
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        LoginError.FAILED
    }

    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { LoginViewModel(appContainer.authRepository, appContainer.sessionHolder) }
        }
    }
}
