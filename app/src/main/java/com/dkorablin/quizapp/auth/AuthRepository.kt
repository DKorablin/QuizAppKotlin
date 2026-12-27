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

/** Проверка учётных данных и смена своего пароля. */
interface AuthRepository {
    /** Проверяет [login] без учёта регистра латинских букв и [password]. Безопасно вызывать из главного потока. */
    suspend fun login(login: String, password: String): LoginResult

    /**
     * Сохраняет новый пароль [newPassword] пользователя [userId] и снимает требование сменить его.
     *
     * Возвращает `false`, если новый пароль совпадает с текущим; база при этом не изменяется.
     */
    suspend fun changePassword(userId: Long, newPassword: String): Boolean
}

/**
 * Проверяет учётные данные по таблице `Users`.
 *
 * @param dispatcher диспетчер для медленного вычисления хеша.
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

    override suspend fun changePassword(userId: Long, newPassword: String): Boolean {
        val user = checkNotNull(users.findById(userId)) { "Пользователь не найден" }.user
        val password = withContext(dispatcher) {
            val isSame = hasher.verify(newPassword, PasswordHash(user.passwordHash, user.passwordSalt))
            if (isSame) null else hasher.hash(newPassword)
        } ?: return false
        check(users.updatePassword(userId, password.hash, password.salt, mustChange = false) == 1) { "Пароль не сохранён" }
        return true
    }
}
