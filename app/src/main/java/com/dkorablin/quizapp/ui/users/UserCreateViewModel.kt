package com.dkorablin.quizapp.ui.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.auth.LoginRules
import com.dkorablin.quizapp.auth.PasswordRules
import com.dkorablin.quizapp.data.db.entity.UserRole
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.NewUser
import com.dkorablin.quizapp.data.repository.UserRepository
import com.dkorablin.quizapp.ui.common.normalizeName
import com.dkorablin.quizapp.ui.common.safeChange
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Ошибка в форме пользователя. Каждая относится к одному полю. */
enum class UserFormError {
    /** Логин не соответствует [LoginRules]. */
    LOGIN_INVALID,

    /** Логин уже занят. */
    LOGIN_DUPLICATE,

    /** Не заполнено имя. */
    NAME_EMPTY,

    /** Пароль не соответствует [PasswordRules]. */
    PASSWORD_SHORT
}

/** Состояние формы. [isBusy] - пользователь сохраняется, кнопка недоступна. */
data class UserCreateState(
    val login: String = "",
    val fullName: String = "",
    val role: UserRole = UserRole.STUDENT,
    val password: String = "",
    val errors: Set<UserFormError> = emptySet(),
    val isBusy: Boolean = false
)

/** ViewModel формы нового пользователя. Введённые значения хранятся здесь, поэтому не теряются при повороте экрана. */
class UserCreateViewModel(private val repository: UserRepository) : ViewModel() {
    private val _state = MutableStateFlow(UserCreateState())
    private val _results = Channel<ChangeResult>(Channel.BUFFERED)

    /** Состояние формы. */
    val state: StateFlow<UserCreateState> = _state.asStateFlow()

    /** Итоги, которые не относятся к полю: сохранено (форму нужно закрыть) или отказ с сообщением. */
    val results: Flow<ChangeResult> = _results.receiveAsFlow()

    /** Запоминает логин и убирает его ошибки. */
    fun setLogin(login: String) {
        if (login == _state.value.login) return
        _state.update { it.copy(login = login, errors = it.errors - UserFormError.LOGIN_INVALID - UserFormError.LOGIN_DUPLICATE) }
    }

    /** Запоминает имя и убирает его ошибку. */
    fun setFullName(fullName: String) {
        if (fullName == _state.value.fullName) return
        _state.update { it.copy(fullName = fullName, errors = it.errors - UserFormError.NAME_EMPTY) }
    }

    /** Запоминает пароль и убирает его ошибку. */
    fun setPassword(password: String) {
        if (password == _state.value.password) return
        _state.update { it.copy(password = password, errors = it.errors - UserFormError.PASSWORD_SHORT) }
    }

    /** Выбирает роль. */
    fun setRole(role: UserRole) = _state.update { it.copy(role = role) }

    /** Проверяет все поля сразу и создаёт пользователя. */
    fun save() {
        val form = _state.value
        if (form.isBusy) return
        val user = NewUser(form.login.trim(), form.fullName.normalizeName(), form.role, form.password)
        val errors = validate(user)
        _state.update { it.copy(errors = errors, isBusy = errors.isEmpty()) }
        if (errors.isNotEmpty()) return
        viewModelScope.launch {
            val result = safeChange { repository.create(user) }
            val isDuplicate = result == ChangeResult.DUPLICATE
            _state.update {
                it.copy(isBusy = false, errors = if (isDuplicate) it.errors + UserFormError.LOGIN_DUPLICATE else it.errors)
            }
            if (!isDuplicate) _results.send(result)
        }
    }

    private fun validate(user: NewUser): Set<UserFormError> = buildSet {
        if (!LoginRules.isValid(user.login)) add(UserFormError.LOGIN_INVALID)
        if (user.fullName.isEmpty()) add(UserFormError.NAME_EMPTY)
        if (!PasswordRules.isLongEnough(user.password)) add(UserFormError.PASSWORD_SHORT)
    }

    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { UserCreateViewModel(appContainer.userRepository) }
        }
    }
}
