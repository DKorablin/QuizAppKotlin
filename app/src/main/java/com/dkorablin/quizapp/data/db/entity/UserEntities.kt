package com.dkorablin.quizapp.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Роль пользователя. */
@Entity(tableName = "Roles", indices = [Index(value = ["Code"], unique = true)])
data class RoleEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "Code") val code: UserRole,
    @ColumnInfo(name = "Name") val name: String
)

/**
 * Учётная запись. Логин сравнивается без учёта регистра латинских букв.
 *
 * @property passwordHash хеш пароля PBKDF2 в Base64; сам пароль нигде не хранится.
 * @property passwordSalt соль хеша в Base64.
 * @property mustChangePassword при следующем входе пользователь обязан сменить пароль.
 */
@Entity(
    tableName = "Users",
    foreignKeys = [
        ForeignKey(entity = RoleEntity::class, parentColumns = ["Id"], childColumns = ["RoleId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index(value = ["Login"], unique = true), Index("RoleId")]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "RoleId") val roleId: Long,
    @ColumnInfo(name = "Login", collate = ColumnInfo.NOCASE) val login: String,
    @ColumnInfo(name = "FullName") val fullName: String,
    @ColumnInfo(name = "PasswordHash") val passwordHash: String,
    @ColumnInfo(name = "PasswordSalt") val passwordSalt: String,
    @ColumnInfo(name = "MustChangePassword") val mustChangePassword: Boolean,
    @ColumnInfo(name = "IsBlocked") val isBlocked: Boolean,
    @ColumnInfo(name = "CreatedAt") val createdAt: Long
)
