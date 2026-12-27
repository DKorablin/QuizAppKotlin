package com.dkorablin.quizapp.auth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет хеширование паролей и его совместимость со стартовой базой. */
@RunWith(AndroidJUnit4::class)
class PasswordHasherTest {
    private val hasher = PasswordHasher()

    @Test
    fun `подходит только исходный пароль`() {
        val stored = hasher.hash("Пароль-1")
        assertTrue(hasher.verify("Пароль-1", stored))
        assertFalse(hasher.verify("пароль-1", stored))
        assertFalse(hasher.verify("Пароль-1 ", stored))
        assertFalse(hasher.verify("", stored))
    }

    @Test
    fun `одинаковые пароли получают разные соли и хеши`() {
        val first = hasher.hash("secret")
        val second = hasher.hash("secret")
        assertNotEquals(first.salt, second.salt)
        assertNotEquals(first.hash, second.hash)
    }

    @Test
    fun `пустой пароль не хешируется`() {
        assertThrows(IllegalArgumentException::class.java) { hasher.hash("") }
    }

    @Test
    fun `повреждённые данные не подходят ни к одному паролю`() {
        val stored = hasher.hash("secret")
        listOf(
            stored.copy(salt = ""),
            stored.copy(hash = ""),
            stored.copy(salt = "A"),
            stored.copy(hash = "A"),
            stored.copy(hash = stored.hash.take(8))
        ).forEach { assertFalse(it.toString(), hasher.verify("secret", it)) }
    }

    @Test
    fun `начальные пароли из quiz db совпадают с логинами`(): Unit = runBlocking {
        val database = AppDatabase.open(ApplicationProvider.getApplicationContext<Context>())
        try {
            val users = database.userDao().observeAll().first().map { it.user }
            assertEquals(setOf("admin", "teacher", "student"), users.map { it.login }.toSet())
            users.forEach { user ->
                val stored = PasswordHash(user.passwordHash, user.passwordSalt)
                assertTrue(user.login, hasher.verify(user.login, stored))
                assertFalse(user.login, hasher.verify("${user.login}1", stored))
            }
        } finally {
            database.close()
        }
    }
}
