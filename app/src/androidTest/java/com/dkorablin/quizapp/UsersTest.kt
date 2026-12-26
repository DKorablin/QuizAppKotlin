package com.dkorablin.quizapp

import android.content.pm.ActivityInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.DrawerActions
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.ui.MainActivity
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.CoreMatchers.not
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Сквозные сценарии управления пользователями под администратором. */
@RunWith(AndroidJUnit4::class)
class UsersTest {
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        setPassword("admin", "admin", mustChange = false)
        deleteTestUser()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        openUsers()
    }

    @After
    fun tearDown() {
        scenario.close()
        deleteTestUser()
    }

    @Test
    fun createdTeacherAppearsInListAndChangesPasswordOnFirstLogin() {
        openForm()
        fillForm(LOGIN)
        selectRole(R.string.role_teacher)
        // Значения хранит ViewModel, поэтому поворот их не сбрасывает.
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(allOf(withId(R.id.etUserLogin), withText(LOGIN)))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(allOf(withId(R.id.etRole), withText(R.string.role_teacher)))
        save()
        waitFor(withText(details(LOGIN, R.string.role_teacher)))

        logout()
        submitLogin(LOGIN, PASSWORD)
        waitFor(withId(R.id.etNewPassword))
    }

    @Test
    fun blockedUserCannotLogInUntilUnblockedWithNewRole() {
        createUser()
        openCard(R.string.user_details, R.string.role_student)
        onView(withId(R.id.swBlocked)).perform(scrollTo(), click())
        save()
        waitFor(withText(details(LOGIN, R.string.role_student, R.string.user_details_blocked)))
        logout()
        submitLogin(LOGIN, PASSWORD)
        waitFor(withText(R.string.login_error_blocked))

        openUsers()
        openCard(R.string.user_details_blocked, R.string.role_student)
        onView(withId(R.id.swBlocked)).perform(scrollTo(), click())
        selectRole(R.string.role_teacher)
        save()
        waitFor(withText(details(LOGIN, R.string.role_teacher)))
    }

    @Test
    fun resetPasswordReplacesOldOne() {
        createUser()
        openCard(R.string.user_details, R.string.role_student)
        onView(withId(R.id.btnResetPassword)).perform(scrollTo(), click())
        waitFor(withId(R.id.etTemporaryPassword))
        onView(withId(R.id.etTemporaryPassword)).perform(replaceText("temporary"), closeSoftKeyboard())
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(allOf(withId(R.id.etTemporaryPassword), withText("temporary")))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(allOf(withId(R.id.etTemporaryPassword), withText("temporary")))
        onView(withText(R.string.action_save)).inRoot(isDialog()).perform(click())
        waitFor(withText(R.string.user_password_reset_done))

        pressBack()
        logout()
        submitLogin(LOGIN, PASSWORD)
        waitFor(withText(R.string.login_error_wrong))
        submitLogin(LOGIN, "temporary")
        waitFor(withId(R.id.etNewPassword))
    }

    @Test
    fun ownRoleAndBlockingAreUnavailable() {
        onView(withText(details("admin", R.string.role_admin))).perform(click())
        waitFor(withText(R.string.user_own_account))
        onView(withId(R.id.swBlocked)).check(matches(not(isEnabled())))
        onView(withId(R.id.etRole)).check(matches(not(isEnabled())))
        onView(withId(R.id.btnSave)).check(matches(not(isDisplayed())))
    }

    @Test
    fun invalidAndDuplicateLoginsAreRejected() {
        openForm()
        fillForm("логин")
        save()
        waitFor(withText(R.string.user_error_login))
        fillForm("Teacher")
        save()
        waitFor(withText(R.string.user_error_duplicate))
    }

    private fun openUsers() {
        loginAs("admin")
        clickMenuItem(R.string.menu_users)
        waitFor(withText(details("student", R.string.role_student)))
    }

    private fun openForm() {
        onView(withId(R.id.btnAdd)).perform(click())
    }

    private fun createUser() {
        openForm()
        fillForm(LOGIN)
        save()
        waitFor(withText(details(LOGIN, R.string.role_student)))
    }

    private fun openCard(format: Int, role: Int) {
        onView(withText(details(LOGIN, role, format))).perform(click())
        waitFor(allOf(withId(R.id.tvUserLogin), withText(LOGIN)))
    }

    private fun selectRole(role: Int) {
        onView(withId(R.id.etRole)).perform(scrollTo(), click())
        onView(withText(role)).inRoot(isPlatformPopup()).perform(click())
    }

    private fun logout() {
        clickMenuItem(R.string.menu_logout)
        waitFor(withId(R.id.btnLogin))
    }

    private fun fillForm(login: String) {
        onView(withId(R.id.etUserLogin)).perform(replaceText(login))
        onView(withId(R.id.etFullName)).perform(replaceText("Проверка Создания"))
        onView(withId(R.id.etUserPassword)).perform(replaceText(PASSWORD), closeSoftKeyboard())
    }

    private fun save() {
        onView(withId(R.id.btnSave)).perform(scrollTo(), click())
    }

    private fun clickMenuItem(title: Int) {
        onView(withId(R.id.drawerLayout)).perform(DrawerActions.open())
        onView(allOf(withText(title), isDescendantOfA(withId(R.id.navigationView)))).perform(click())
    }

    private fun details(login: String, role: Int, format: Int = R.string.user_details): String {
        val application = ApplicationProvider.getApplicationContext<QuizApplication>()
        return application.getString(format, login, application.getString(role))
    }

    /** Приложение пользователей не удаляет, поэтому тест убирает за собой напрямую в базе. */
    private fun deleteTestUser() {
        val database = ApplicationProvider.getApplicationContext<QuizApplication>().container.database
        database.openHelper.writableDatabase.execSQL("DELETE FROM Users WHERE Login = '$LOGIN'")
    }

    private companion object {
        const val LOGIN = "espresso.user"
        const val PASSWORD = "secret1"
    }
}
