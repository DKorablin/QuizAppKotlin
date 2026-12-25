package com.dkorablin.quizapp.data.repository

import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.auth.PasswordHasher
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.entity.UserEntity
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Учётная запись для экранов: без хеша и соли пароля. */
data class UserSummary(val id: Long, val login: String, val fullName: String, val role: UserRole)

/** Данные новой учётной записи. [password] в базе не сохраняется, хранится только его хеш. */
data class NewUser(val login: String, val fullName: String, val role: UserRole, val password: String)

/** Учётные записи. Работать с ними может только администратор. */
interface UserRepository {
    /** Все пользователи по логину; список обновляется при изменении данных. Без прав список пустой. */
    fun observeAll(): Flow<List<UserSummary>>

    /** Создаёт пользователя. При первом входе он обязан сменить пароль, который задал администратор. */
    suspend fun create(user: NewUser): ChangeResult
}

/**
 * Учётные записи в базе данных. Права проверяются до обращения к базе.
 *
 * @param dispatcher диспетчер для медленного вычисления хеша.
 * @param now текущее время в миллисекундах.
 * @param currentUser возвращает пользователя, который работает с приложением.
 */
class RoomUserRepository(
    db: AppDatabase,
    private val hasher: PasswordHasher,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = System::currentTimeMillis,
    private val currentUser: () -> CurrentUser?
) : UserRepository {
    private val users = db.userDao()
    private val roles = db.roleDao()

    override fun observeAll(): Flow<List<UserSummary>> {
        if (!AccessPolicy.canManageUsers(currentUser())) return flowOf(emptyList())
        return users.observeAll().map { list -> list.map { UserSummary(it.user.id, it.user.login, it.user.fullName, it.role) } }
    }

    override suspend fun create(user: NewUser): ChangeResult {
        if (!AccessPolicy.canManageUsers(currentUser())) return ChangeResult.DENIED
        if (users.findByLogin(user.login) != null) return ChangeResult.DUPLICATE
        val role = checkNotNull(roles.findByCode(user.role)) { "В базе нет роли ${user.role.code}" }
        val password = withContext(dispatcher) { hasher.hash(user.password) }
        users.insert(
            UserEntity(
                roleId = role.id,
                login = user.login,
                fullName = user.fullName,
                passwordHash = password.hash,
                passwordSalt = password.salt,
                mustChangePassword = true,
                isBlocked = false,
                createdAt = now()
            )
        )
        return ChangeResult.DONE
    }
}
