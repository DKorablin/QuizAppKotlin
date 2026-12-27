package com.dkorablin.quizapp.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.dkorablin.quizapp.data.db.entity.RoleEntity
import com.dkorablin.quizapp.data.db.entity.UserEntity
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.flow.Flow

/** Пользователь вместе с кодом его роли. */
data class UserWithRole(@Embedded val user: UserEntity, @ColumnInfo(name = "RoleCode") val role: UserRole)

/** Доступ к ролям. Набор ролей постоянный, приложение его не меняет. */
@Dao
interface RoleDao {
    /** Все роли в порядке добавления. */
    @Query("SELECT * FROM Roles ORDER BY Id")
    suspend fun getAll(): List<RoleEntity>

    /** Роль по коду или `null`, если её нет. */
    @Query("SELECT * FROM Roles WHERE Code = :code")
    suspend fun findByCode(code: UserRole): RoleEntity?

    /** Добавляет роль и возвращает её идентификатор. */
    @Insert
    suspend fun insert(role: RoleEntity): Long
}

/** Доступ к учётным записям. Удаления нет: пользователь блокируется, чтобы сохранить его тесты и попытки. */
@Dao
interface UserDao {
    /** Все пользователи по логину; список обновляется при изменении данных. */
    @Query("SELECT Users.*, Roles.Code AS RoleCode FROM Users INNER JOIN Roles ON Roles.Id = Users.RoleId ORDER BY Users.Login")
    fun observeAll(): Flow<List<UserWithRole>>

    /** Пользователь по идентификатору. */
    @Query("SELECT Users.*, Roles.Code AS RoleCode FROM Users INNER JOIN Roles ON Roles.Id = Users.RoleId WHERE Users.Id = :id")
    suspend fun findById(id: Long): UserWithRole?

    /** Пользователь по логину без учёта регистра латинских букв. */
    @Query("SELECT Users.*, Roles.Code AS RoleCode FROM Users INNER JOIN Roles ON Roles.Id = Users.RoleId WHERE Users.Login = :login")
    suspend fun findByLogin(login: String): UserWithRole?

    /** Количество незаблокированных пользователей с ролью [role]. Нужно, чтобы не остаться без администратора. */
    @Query("SELECT COUNT(*) FROM Users INNER JOIN Roles ON Roles.Id = Users.RoleId WHERE Roles.Code = :role AND Users.IsBlocked = 0")
    suspend fun countActive(role: UserRole): Int

    /**
     * Добавляет пользователя и возвращает его идентификатор.
     *
     * @throws android.database.sqlite.SQLiteConstraintException если логин уже занят.
     */
    @Insert
    suspend fun insert(user: UserEntity): Long

    /** Заменяет пароль пользователя [id], не затрагивая остальные поля. Возвращает количество изменённых записей. */
    @Query("UPDATE Users SET PasswordHash = :hash, PasswordSalt = :salt, MustChangePassword = :mustChange WHERE Id = :id")
    suspend fun updatePassword(id: Long, hash: String, salt: String, mustChange: Boolean): Int

    /** Меняет роль и блокировку пользователя [id]. Возвращает количество изменённых записей. */
    @Query("UPDATE Users SET RoleId = :roleId, IsBlocked = :isBlocked WHERE Id = :id")
    suspend fun updateAccess(id: Long, roleId: Long, isBlocked: Boolean): Int

    /** Сохраняет изменения пользователя и возвращает количество изменённых записей. */
    @Update
    suspend fun update(user: UserEntity): Int
}
