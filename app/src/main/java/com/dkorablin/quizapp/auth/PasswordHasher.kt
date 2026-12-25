package com.dkorablin.quizapp.auth

import android.util.Base64
import androidx.annotation.WorkerThread
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Хеш пароля и его соль в том виде, в котором они хранятся в таблице `Users`.
 *
 * @property hash хеш PBKDF2 в Base64.
 * @property salt соль в Base64.
 */
data class PasswordHash(val hash: String, val salt: String)

/**
 * Хеширует и проверяет пароли по алгоритму PBKDF2 (HMAC-SHA1).
 *
 * HMAC-SHA1 выбран потому, что вариант с SHA-256 есть только с Android 8, а приложение работает с Android 7.
 * Параметры должны совпадать с `database/build_quiz_db.py`: после их изменения старые пароли не подойдут.
 */
class PasswordHasher {
    private val random = SecureRandom()

    /**
     * Создаёт хеш непустого пароля [password] с новой случайной солью.
     *
     * Вычисление намеренно медленное, вызывать его нужно вне главного потока.
     */
    @WorkerThread
    fun hash(password: String): PasswordHash {
        require(password.isNotEmpty()) { "Пароль не может быть пустым" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return PasswordHash(
            hash = Base64.encodeToString(deriveKey(password, salt), Base64.NO_WRAP),
            salt = Base64.encodeToString(salt, Base64.NO_WRAP)
        )
    }

    /**
     * Возвращает `true`, если пароль [password] соответствует сохранённому хешу [expected].
     *
     * Для пустого пароля и повреждённых данных возвращает `false`. Вызывать нужно вне главного потока.
     */
    @WorkerThread
    fun verify(password: String, expected: PasswordHash): Boolean {
        val salt = decode(expected.salt)
        val hash = decode(expected.hash)
        if (password.isEmpty() || salt == null || hash == null) return false
        // Время сравнения не зависит от того, сколько байтов совпало.
        return MessageDigest.isEqual(hash, deriveKey(password, salt))
    }

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Возвращает байты строки Base64 или `null`, если строка пустая или повреждена. */
    private fun decode(value: String): ByteArray? =
        runCatching { Base64.decode(value, Base64.NO_WRAP) }.getOrNull()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val ALGORITHM = "PBKDF2WithHmacSHA1"
        const val ITERATIONS = 120_000
        const val SALT_BYTES = 16
        const val KEY_BITS = 160
    }
}
