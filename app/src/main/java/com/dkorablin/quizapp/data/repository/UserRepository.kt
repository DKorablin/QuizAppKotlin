package com.dkorablin.quizapp.data.repository

import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.auth.PasswordHasher
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.dao.UserWithRole
import com.dkorablin.quizapp.data.db.entity.UserEntity
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Учётная запись для экранов: без хеша и соли пароля. */
data class UserSummary(val id: Long, val login: String, val fullName: String, val role: UserRole, val isBlocked: Boolean = false)

/** Данные новой учётной записи. [password] в базе не сохраняется, хранится только его хеш. */
data class NewUser(val login: String, val fullName: String, val role: UserRole, val password: String)

/** Учётные записи. Работать с ними может только администратор. */
interface UserRepository {
    /** Все пользователи по логину; список обновляется при изменении данных. Без прав список пустой. */
    fun observeAll(): Flow<List<UserSummary>>

    /** Создаёт пользователя. При первом входе он обязан сменить пароль, который задал администратор. */
    suspend fun create(user: NewUser): ChangeResult

    /** Пользователь по идентификатору или `null`, если его нет или не хватает прав. */
    suspend fun find(id: Long): UserSummary?

    /** Меняет роль и блокировку. Для своей учётной записи это запрещено. */
    suspend fun updateAccess(id: Long, role: UserRole, isBlocked: Boolean): ChangeResult

    /** Задаёт временный пароль [password]: при следующем входе пользователь обязан его сменить. */
    suspend fun resetPassword(id: Long, password: String): ChangeResult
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
        return users.observeAll().map { list -> list.map { it.toSummary() } }
    }

    override suspend fun create(user: NewUser): ChangeResult {
        if (!AccessPolicy.canManageUsers(currentUser())) return ChangeResult.DENIED
        if (users.findByLogin(user.login) != null) return ChangeResult.DUPLICATE
        val roleId = roleId(user.role)
        val password = withContext(dispatcher) { hasher.hash(user.password) }
        users.insert(
            UserEntity(
                roleId = roleId,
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

    override suspend fun find(id: Long): UserSummary? =
        if (AccessPolicy.canManageUsers(currentUser())) users.findById(id)?.toSummary() else null

    override suspend fun updateAccess(id: Long, role: UserRole, isBlocked: Boolean): ChangeResult {
        if (!AccessPolicy.canRestrictUser(currentUser(), id)) return ChangeResult.DENIED
        return resultOf(users.updateAccess(id, roleId(role), isBlocked))
    }

    override suspend fun resetPassword(id: Long, password: String): ChangeResult {
        if (!AccessPolicy.canManageUsers(currentUser())) return ChangeResult.DENIED
        val hash = withContext(dispatcher) { hasher.hash(password) }
        return resultOf(users.updatePassword(id, hash.hash, hash.salt, mustChange = true))
    }

    private suspend fun roleId(role: UserRole): Long = checkNotNull(roles.findByCode(role)) { "В базе нет роли ${role.code}" }.id

    private fun resultOf(changedRows: Int) = if (changedRows == 0) ChangeResult.NOT_FOUND else ChangeResult.DONE

    private fun UserWithRole.toSummary() = UserSummary(user.id, user.login, user.fullName, role, user.isBlocked)
}
