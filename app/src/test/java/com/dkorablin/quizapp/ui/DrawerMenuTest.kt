package com.dkorablin.quizapp.ui

import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.data.db.entity.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверяет состав меню для каждой роли. */
class DrawerMenuTest {
    @Test
    fun `состав разделов зависит от роли`() {
        val student = listOf(R.id.testsFragment, R.id.historyFragment, R.id.helpFragment)
        val teacher = listOf(
            R.id.testsFragment,
            R.id.historyFragment,
            R.id.referencesFragment,
            R.id.importFragment,
            R.id.helpFragment
        )
        assertEquals(emptyList<Int>(), DrawerMenu.sectionsFor(null).toList())
        assertEquals(student, DrawerMenu.sectionsFor(user(UserRole.STUDENT)).toList())
        assertEquals(teacher, DrawerMenu.sectionsFor(user(UserRole.TEACHER)).toList())
        assertEquals((teacher + R.id.usersFragment).toSet(), DrawerMenu.sectionsFor(user(UserRole.ADMIN)))
        assertEquals(DrawerMenu.all, DrawerMenu.sectionsFor(user(UserRole.ADMIN)))
    }

    @Test
    fun `на входе, прохождении и результате меню закрыто`() {
        listOf(R.id.loginFragment, R.id.runFragment, R.id.resultFragment, R.id.errorFragment).forEach {
            assertFalse(DrawerMenu.isSection(it))
        }
        assertTrue(DrawerMenu.isSection(R.id.helpFragment))
    }

    private fun user(role: UserRole) = CurrentUser(1, role.code, role.name, role)
}
