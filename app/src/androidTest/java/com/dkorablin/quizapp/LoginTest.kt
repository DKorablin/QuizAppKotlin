package com.dkorablin.quizapp

import android.content.pm.ActivityInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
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
import com.dkorablin.quizapp.auth.PasswordHasher
import com.dkorablin.quizapp.auth.PasswordRules
import com.dkorablin.quizapp.ui.MainActivity
import kotlinx.coroutines.runBlocking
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
        resetAdminPassword()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario.close()
    }

    @Test
    fun teacherAndStudentLogInAndOut() {
        listOf("teacher", "student").forEach { login ->
            loginAs(login)
            logout()
        }
    }

    @Test
    fun adminMustChangePasswordOnFirstLogin() {
        submitLogin("admin", "admin")
        waitFor(withId(R.id.etNewPassword))
        submitPassword("admin", "admin")
        waitFor(withText(shortPasswordMessage()))
        submitPassword(NEW_PASSWORD, "другой пароль")
        waitFor(withText(R.string.password_error_mismatch))
        submitPassword(NEW_PASSWORD, NEW_PASSWORD)
        waitFor(withId(R.id.rvTests))
        logout()

        submitLogin("admin", "admin")
        waitFor(withText(R.string.login_error_wrong))
        // С новым паролем диалог больше не появляется.
        loginAs("admin", NEW_PASSWORD)
    }

    @Test
    fun passwordDialogSurvivesRotationAndCancelKeepsLoginOpen() {
        submitLogin("admin", "admin")
        waitFor(withId(R.id.etNewPassword))
        onView(withId(R.id.etNewPassword)).perform(replaceText(NEW_PASSWORD), closeSoftKeyboard())
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(withId(R.id.etNewPassword))
        onView(withId(R.id.etNewPassword)).check(matches(withText(NEW_PASSWORD)))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(withId(R.id.etNewPassword))

        onView(withText(R.string.action_cancel)).perform(click())
        waitFor(withId(R.id.btnLogin))
        onView(withId(R.id.etNewPassword)).check(doesNotExist())
        onView(withId(R.id.rvTests)).check(doesNotExist())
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

    private fun logout() {
        onView(withId(R.id.drawerLayout)).perform(DrawerActions.open())
        onView(withText(R.string.menu_logout)).perform(click())
        waitFor(withId(R.id.btnLogin))
        onView(withId(R.id.rvTests)).check(doesNotExist())
    }

    private fun submitPassword(password: String, repeated: String) {
        onView(withId(R.id.etNewPassword)).perform(replaceText(password))
        onView(withId(R.id.etRepeatPassword)).perform(replaceText(repeated), closeSoftKeyboard())
        onView(withText(R.string.password_save)).perform(click())
    }

    private fun shortPasswordMessage() = ApplicationProvider.getApplicationContext<QuizApplication>()
        .getString(R.string.password_error_short, PasswordRules.MIN_LENGTH)

    /** Возвращает администратору начальный пароль: тесты выполняются на одной базе в любом порядке. */
    private fun resetAdminPassword() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<QuizApplication>()
        val users = application.container.database.userDao()
        val password = PasswordHasher().hash("admin")
        users.updatePassword(checkNotNull(users.findByLogin("admin")).user.id, password.hash, password.salt, mustChange = true)
    }

    private companion object {
        const val NEW_PASSWORD = "Пароль-1"
    }
}
