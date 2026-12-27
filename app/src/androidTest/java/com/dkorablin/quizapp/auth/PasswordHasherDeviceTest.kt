package com.dkorablin.quizapp.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет, что криптография Android даёт тот же хеш, что и `database/build_quiz_db.py`. */
@RunWith(AndroidJUnit4::class)
class PasswordHasherDeviceTest {
    @Test
    fun matchesHashFromPythonScript() {
        val stored = PasswordHash(hash = "ssxD2nShgMs92LfJ4hVGaf3X7ks=", salt = "AAECAwQFBgcICQoLDA0ODw==")
        val hasher = PasswordHasher()
        assertTrue(hasher.verify("Пароль-1", stored))
        assertFalse(hasher.verify("Пароль-2", stored))
    }
}
