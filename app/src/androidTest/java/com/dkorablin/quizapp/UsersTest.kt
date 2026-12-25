package com.dkorablin.quizapp

import android.content.pm.ActivityInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.contrib.DrawerActions
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.ui.MainActivity
import org.hamcrest.CoreMatchers.allOf
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Сквозные сценарии создания пользователей под администратором. */
@RunWith(AndroidJUnit4::class)
class UsersTest {
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        setPassword("admin", "admin", mustChange = false)
        deleteTestUser()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        loginAs("admin")
        clickMenuItem(R.string.menu_users)
        waitFor(withText(details("student", R.string.role_student)))
        onView(withId(R.id.btnAdd)).perform(click())
    }

    @After
    fun tearDown() {
        scenario.close()
        deleteTestUser()
    }

    @Test
    fun createdTeacherAppearsInListAndChangesPasswordOnFirstLogin() {
        fillForm(LOGIN)
        onView(withId(R.id.etRole)).perform(scrollTo(), click())
        onView(withText(R.string.role_teacher)).inRoot(isPlatformPopup()).perform(click())
        // Значения хранит ViewModel, поэтому поворот их не сбрасывает.
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(allOf(withId(R.id.etUserLogin), withText(LOGIN)))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(allOf(withId(R.id.etRole), withText(R.string.role_teacher)))
        save()
        waitFor(withText(details(LOGIN, R.string.role_teacher)))

        clickMenuItem(R.string.menu_logout)
        waitFor(withId(R.id.btnLogin))
        submitLogin(LOGIN, PASSWORD)
        waitFor(withId(R.id.etNewPassword))
    }

    @Test
    fun invalidAndDuplicateLoginsAreRejected() {
        fillForm("логин")
        save()
        waitFor(withText(R.string.user_error_login))
        fillForm("Teacher")
        save()
        waitFor(withText(R.string.user_error_duplicate))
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

    private fun details(login: String, role: Int): String {
        val application = ApplicationProvider.getApplicationContext<QuizApplication>()
        return application.getString(R.string.user_details, login, application.getString(role))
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
