package com.dkorablin.quizapp.auth

import com.dkorablin.quizapp.data.db.dao.UserDao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Итог проверки логина и пароля. */
sealed interface LoginResult {
    /** Вход разрешён пользователю [user]. */
    data class Success(val user: CurrentUser) : LoginResult

    /** Логин не найден или пароль не подходит. Причина не уточняется, чтобы не подсказывать чужие логины. */
    data object WrongCredentials : LoginResult

    /** Пароль верный, но учётная запись заблокирована администратором. */
    data object Blocked : LoginResult
}

/** Проверка учётных данных. */
interface AuthRepository {
    /** Проверяет [login] без учёта регистра латинских букв и [password]. Безопасно вызывать из главного потока. */
    suspend fun login(login: String, password: String): LoginResult
}

/**
 * Проверяет учётные данные по таблице `Users`.
 *
 * @param dispatcher поток для медленного вычисления хеша.
 */
class RoomAuthRepository(
    private val users: UserDao,
    private val hasher: PasswordHasher,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : AuthRepository {
    override suspend fun login(login: String, password: String): LoginResult {
        val found = users.findByLogin(login) ?: return LoginResult.WrongCredentials
        val user = found.user
        val isValid = withContext(dispatcher) { hasher.verify(password, PasswordHash(user.passwordHash, user.passwordSalt)) }
        return when {
            !isValid -> LoginResult.WrongCredentials
            user.isBlocked -> LoginResult.Blocked
            else -> LoginResult.Success(CurrentUser(user.id, user.login, user.fullName, found.role, user.mustChangePassword))
        }
    }
}
