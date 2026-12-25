package com.dkorablin.quizapp.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.auth.AuthRepository
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.auth.LoginResult
import com.dkorablin.quizapp.auth.PasswordRules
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

/** Причина, по которой новый пароль не сохранён. */
enum class PasswordChangeError {
    /** Пароль короче, чем требует [PasswordRules]. */
    TOO_SHORT,

    /** Пароль и его повтор различаются. */
    MISMATCH,

    /** Новый пароль совпадает с текущим. */
    SAME_AS_CURRENT,

    /** Не удалось записать в базу. */
    FAILED
}

/** Состояние диалога смены пароля. [isSaving] - пароль сохраняется. */
data class PasswordChangeState(val isSaving: Boolean = false, val error: PasswordChangeError? = null)

/**
 * ViewModel экрана входа: проверяет учётные данные и запоминает пользователя в [SessionHolder].
 *
 * Если пользователь обязан сменить пароль, в [SessionHolder] он попадает только после смены.
 */
class LoginViewModel(private val repository: AuthRepository, private val sessionHolder: SessionHolder) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    private val _passwordChange = MutableStateFlow<PasswordChangeState?>(null)
    private val _loggedIn = Channel<Unit>(Channel.BUFFERED)

    /** Пользователь, который ввёл верный пароль, но ещё должен его сменить. */
    private var pendingUser: CurrentUser? = null

    /** Состояние экрана. */
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    /** Состояние диалога смены пароля или `null`, если смена не требуется. */
    val passwordChange: StateFlow<PasswordChangeState?> = _passwordChange.asStateFlow()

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

    /** Сохраняет новый пароль и завершает вход. Повторное нажатие во время сохранения игнорируется. */
    fun changePassword(password: String, repeated: String) {
        val user = pendingUser ?: return
        if (_passwordChange.value?.isSaving == true) return
        when {
            !PasswordRules.isLongEnough(password) -> _passwordChange.value = PasswordChangeState(error = PasswordChangeError.TOO_SHORT)
            password != repeated -> _passwordChange.value = PasswordChangeState(error = PasswordChangeError.MISMATCH)
            else -> {
                _passwordChange.value = PasswordChangeState(isSaving = true)
                viewModelScope.launch { save(user, password) }
            }
        }
    }

    /** Отказ от смены пароля: вход не выполняется. */
    fun cancelPasswordChange() {
        pendingUser = null
        _passwordChange.value = null
    }

    private fun requestPasswordChange(user: CurrentUser) {
        pendingUser = user
        _passwordChange.value = PasswordChangeState()
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun save(user: CurrentUser, password: String) {
        val error = try {
            if (repository.changePassword(user.id, password)) null else PasswordChangeError.SAME_AS_CURRENT
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            PasswordChangeError.FAILED
        }
        if (error != null) {
            _passwordChange.value = PasswordChangeState(error = error)
        } else {
            cancelPasswordChange()
            open(user.copy(mustChangePassword = false))
        }
    }

    private suspend fun open(user: CurrentUser) {
        sessionHolder.login(user)
        _loggedIn.send(Unit)
    }

    /** Возвращает ошибку или `null`, если пароль верный. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun check(login: String, password: String): LoginError? = try {
        when (val result = repository.login(login, password)) {
            is LoginResult.Success -> {
                if (result.user.mustChangePassword) requestPasswordChange(result.user) else open(result.user)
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
