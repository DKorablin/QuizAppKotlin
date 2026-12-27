package com.dkorablin.quizapp.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверяет требования к логину. */
class LoginRulesTest {
    @Test
    fun `латиница, цифры и разделители подходят`() {
        listOf("abc", "Ivanov.I_I-2", "a".repeat(30)).forEach { assertTrue(it, LoginRules.isValid(it)) }
    }

    @Test
    fun `кириллица, пробелы и неверная длина не подходят`() {
        listOf("", "ab", "a".repeat(31), "иванов", "ivan ov", "ivan@ov").forEach { assertFalse(it, LoginRules.isValid(it)) }
    }
}
