package com.dkorablin.quizapp

import androidx.annotation.StringRes
import androidx.core.view.children
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.DrawerActions
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.ui.MainActivity
import com.google.android.material.navigation.NavigationView
import org.hamcrest.CoreMatchers.allOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет на устройстве состав бокового меню для каждой роли и переходы по его пунктам. */
@RunWith(AndroidJUnit4::class)
class DrawerMenuTest {
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        // Диалог смены пароля проверяет LoginTest, здесь администратор входит сразу.
        setPassword("admin", "admin", mustChange = false)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario.close()
    }

    @Test
    fun studentSeesFourItems() = checkMenu("student", STUDENT_ITEMS)

    @Test
    fun teacherSeesSixItems() = checkMenu("teacher", TEACHER_ITEMS)

    @Test
    fun adminSeesAllSevenItems() = checkMenu("admin", ADMIN_ITEMS)

    @Test
    fun menuIsRebuiltWhenAnotherUserLogsIn() {
        checkMenu("admin", ADMIN_ITEMS)
        clickItem(R.string.menu_logout)
        waitFor(withId(R.id.btnLogin))
        checkMenu("student", STUDENT_ITEMS)
    }

    @Test
    fun everySectionOpensAndBackReturnsToTests() {
        loginAs("admin")
        (ADMIN_ITEMS - R.string.menu_tests - R.string.menu_logout).forEach { section ->
            openMenu()
            clickItem(section)
            checkScreen(section)
        }
        pressBack()
        checkScreen(R.string.menu_tests)
        waitFor(withId(R.id.rvTests))
    }

    /** Входит под пользователем [login] и сверяет пункты меню и их порядок с [expected]. */
    private fun checkMenu(login: String, expected: List<Int>) {
        loginAs(login)
        openMenu()
        scenario.onActivity { activity ->
            val menu = activity.findViewById<NavigationView>(R.id.navigationView).menu
            val visible = menu.children.filter { it.isVisible && it.isEnabled }.map { it.title.toString() }.toList()
            assertEquals(expected.map(activity::getString), visible)
        }
        expected.forEach { onView(menuItem(it)).check(matches(isDisplayed())) }
    }

    /** Сверяет заголовок открытого экрана и отмеченный пункт меню с разделом [section]. */
    private fun checkScreen(@StringRes section: Int) {
        onView(allOf(withText(section), isDescendantOfA(withId(R.id.toolbar)))).check(matches(isDisplayed()))
        scenario.onActivity { activity ->
            val checked = activity.findViewById<NavigationView>(R.id.navigationView).checkedItem
            assertEquals(activity.getString(section), checked?.title)
        }
    }

    private fun openMenu() {
        onView(withId(R.id.drawerLayout)).perform(DrawerActions.open())
    }

    private fun clickItem(@StringRes title: Int) {
        onView(menuItem(title)).perform(click())
    }

    private fun menuItem(@StringRes title: Int) = allOf(withText(title), isDescendantOfA(withId(R.id.navigationView)))

    private companion object {
        val STUDENT_ITEMS = listOf(R.string.menu_tests, R.string.menu_history, R.string.menu_help, R.string.menu_logout)
        val TEACHER_ITEMS = listOf(
            R.string.menu_tests,
            R.string.menu_history,
            R.string.menu_references,
            R.string.menu_import,
            R.string.menu_help,
            R.string.menu_logout
        )
        val ADMIN_ITEMS = listOf(
            R.string.menu_tests,
            R.string.menu_history,
            R.string.menu_references,
            R.string.menu_import,
            R.string.menu_users,
            R.string.menu_help,
            R.string.menu_logout
        )
    }
}
