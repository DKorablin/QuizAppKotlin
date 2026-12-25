package com.dkorablin.quizapp

import android.content.pm.ActivityInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.DrawerActions
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.ui.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Сквозные сценарии входа и выхода. */
@RunWith(AndroidJUnit4::class)
class LoginTest {
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario.close()
    }

    @Test
    fun everyRoleLogsInAndOut() {
        listOf("admin", "teacher", "student").forEach { login ->
            loginAs(login)
            onView(withId(R.id.drawerLayout)).perform(DrawerActions.open())
            onView(withText(R.string.menu_logout)).perform(click())
            waitFor(withId(R.id.btnLogin))
            onView(withId(R.id.rvTests)).check(doesNotExist())
        }
    }

    @Test
    fun wrongPasswordShowsMessageAndKeepsLoginOpen() {
        submitLogin("student", "teacher")
        waitFor(withText(R.string.login_error_wrong))
        onView(withId(R.id.btnLogin)).check(matches(isDisplayed()))
    }

    @Test
    fun rotationKeepsEnteredLogin() {
        onView(withId(R.id.etLogin)).perform(replaceText("teacher"), closeSoftKeyboard())
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(withText("teacher"))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(withText("teacher"))
    }

    @Test
    fun restoredScreenWithoutUserReturnsToLogin() {
        loginAs("student")
        // Так выглядит приложение после выгрузки процесса: стек экранов восстановлен, а пользователь потерян.
        scenario.onActivity { (it.application as QuizApplication).container.sessionHolder.logout() }
        scenario.recreate()
        waitFor(withId(R.id.btnLogin))
        onView(withId(R.id.rvTests)).check(doesNotExist())
    }
}
