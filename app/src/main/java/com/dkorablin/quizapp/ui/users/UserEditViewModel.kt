package com.dkorablin.quizapp.ui.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.PasswordRules
import com.dkorablin.quizapp.data.db.entity.UserRole
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.UserRepository
import com.dkorablin.quizapp.data.repository.UserSummary
import com.dkorablin.quizapp.ui.common.safeChange
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Состояние карточки пользователя.
 *
 * @property user сохранённые данные или `null`, пока они не прочитаны.
 * @property role выбранная роль.
 * @property isBlocked выбранное состояние блокировки.
 * @property isBusy данные читаются или сохраняются, кнопки недоступны.
 */
data class UserEditState(
    val user: UserSummary? = null,
    val role: UserRole = UserRole.STUDENT,
    val isBlocked: Boolean = false,
    val isBusy: Boolean = true
)

/** Состояние диалога сброса пароля. */
data class PasswordResetState(val isTooShort: Boolean = false, val isSaving: Boolean = false)

/** События, которые экран выполняет один раз. */
sealed interface UserEditEvent {
    /** Роль и блокировка сохранены: закрыть экран. */
    data object Saved : UserEditEvent

    /** Пароль сброшен: показать сообщение. */
    data object PasswordReset : UserEditEvent

    /** Изменение отклонено по причине [reason]. */
    data class Rejected(val reason: ChangeResult) : UserEditEvent
}

/**
 * ViewModel карточки пользователя: роль, блокировка и сброс пароля.
 *
 * @param canRestrict можно ли менять роль и блокировку: для своей учётной записи это запрещено.
 */
class UserEditViewModel(private val repository: UserRepository, private val userId: Long, val canRestrict: Boolean) : ViewModel() {
    private val _state = MutableStateFlow(UserEditState())
    private val _passwordReset = MutableStateFlow<PasswordResetState?>(null)
    private val _events = Channel<UserEditEvent>(Channel.BUFFERED)

    /** Состояние экрана. */
    val state: StateFlow<UserEditState> = _state.asStateFlow()

    /** Состояние диалога сброса пароля или `null`, если он закрыт. */
    val passwordReset: StateFlow<PasswordResetState?> = _passwordReset.asStateFlow()

    /** Одноразовые события. */
    val events: Flow<UserEditEvent> = _events.receiveAsFlow()

    init {
        load()
    }

    /** Выбирает роль. */
    fun setRole(role: UserRole) = _state.update { it.copy(role = role) }

    /** Включает или снимает блокировку. */
    fun setBlocked(isBlocked: Boolean) = _state.update { it.copy(isBlocked = isBlocked) }

    /** Сохраняет роль и блокировку. */
    fun save() {
        val form = _state.value
        if (form.isBusy || !canRestrict) return
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val result = safeChange { repository.updateAccess(userId, form.role, form.isBlocked) }
            _state.update { it.copy(isBusy = false) }
            _events.send(if (result == ChangeResult.DONE) UserEditEvent.Saved else UserEditEvent.Rejected(result))
        }
    }

    /** Открывает диалог сброса пароля. */
    fun startPasswordReset() {
        if (!_state.value.isBusy) _passwordReset.value = PasswordResetState()
    }

    /** Закрывает диалог без изменений. */
    fun cancelPasswordReset() {
        _passwordReset.value = null
    }

    /** Сохраняет временный пароль [password]. Повторное нажатие во время сохранения игнорируется. */
    fun resetPassword(password: String) {
        val dialog = _passwordReset.value ?: return
        if (dialog.isSaving) return
        if (!PasswordRules.isLongEnough(password)) {
            _passwordReset.value = PasswordResetState(isTooShort = true)
            return
        }
        _passwordReset.value = PasswordResetState(isSaving = true)
        viewModelScope.launch {
            val result = safeChange { repository.resetPassword(userId, password) }
            _passwordReset.value = null
            _events.send(if (result == ChangeResult.DONE) UserEditEvent.PasswordReset else UserEditEvent.Rejected(result))
        }
    }

    /** Если пользователя прочитать не удалось, экран остаётся недоступным и показывает причину. */
    private fun load() {
        viewModelScope.launch {
            val result = safeChange {
                val user = repository.find(userId)
                if (user != null) _state.value = UserEditState(user, user.role, user.isBlocked, isBusy = false)
                if (user != null) ChangeResult.DONE else ChangeResult.NOT_FOUND
            }
            if (result != ChangeResult.DONE) _events.send(UserEditEvent.Rejected(result))
        }
    }

    companion object {
        /** Аргумент экрана с идентификатором пользователя; совпадает с `argument` в `nav_graph.xml`. */
        const val KEY_ID = "userId"

        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val userId = createSavedStateHandle()[KEY_ID] ?: 0L
                val canRestrict = AccessPolicy.canRestrictUser(appContainer.sessionHolder.user.value, userId)
                UserEditViewModel(appContainer.userRepository, userId, canRestrict)
            }
        }
    }
}
