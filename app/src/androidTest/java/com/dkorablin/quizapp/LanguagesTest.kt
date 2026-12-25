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
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.hamcrest.CoreMatchers.allOf
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Сквозные сценарии справочника языков под преподавателем. */
@RunWith(AndroidJUnit4::class)
class LanguagesTest {
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        deleteTestLanguages()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        openLanguages()
    }

    @After
    fun tearDown() {
        scenario.close()
        deleteTestLanguages()
    }

    @Test
    fun languageIsAddedRenamedAndDeleted() {
        onView(withId(R.id.btnAdd)).perform(click())
        submitName(NAME)
        waitFor(withText(NAME))

        // Данные читаются из базы и после перезапуска экрана с новым входом.
        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        openLanguages()
        waitFor(withText(NAME))

        onView(withText(NAME)).perform(click())
        waitFor(allOf(withId(R.id.etName), withText(NAME)))
        submitName(RENAMED)
        waitFor(withText(RENAMED))
        onView(withText(NAME)).check(doesNotExist())

        delete(RENAMED)
        waitFor(withText(R.string.language_deleted))
        onView(withText(RENAMED)).check(doesNotExist())
    }

    @Test
    fun emptyAndDuplicateNamesAreRejected() {
        onView(withId(R.id.btnAdd)).perform(click())
        submitName("  ")
        waitFor(withText(R.string.name_error_empty))
        submitName("kotlin")
        waitFor(withText(R.string.language_error_duplicate))
    }

    @Test
    fun languageWithTopicsIsNotDeleted() {
        delete("Kotlin")
        waitFor(withText(R.string.language_in_use))
        onView(withText("Kotlin")).check(matches(isDisplayed()))
    }

    @Test
    fun rotationKeepsTextAndArrowReturnsToList() {
        onView(withId(R.id.btnAdd)).perform(click())
        onView(withId(R.id.etName)).perform(replaceText(NAME), closeSoftKeyboard())
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(allOf(withId(R.id.etName), withText(NAME)))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(allOf(withId(R.id.etName), withText(NAME)))

        onView(withContentDescription(R.string.navigate_back)).perform(click())
        waitFor(withId(R.id.rvItems))
        onView(withText(NAME)).check(doesNotExist())
    }

    private fun openLanguages() {
        loginAs("teacher")
        onView(withId(R.id.drawerLayout)).perform(DrawerActions.open())
        onView(allOf(withText(R.string.menu_references), isDescendantOfA(withId(R.id.navigationView)))).perform(click())
        onView(withId(R.id.cardLanguages)).perform(click())
        waitFor(withText("Kotlin"))
    }

    private fun submitName(name: String) {
        onView(withId(R.id.etName)).perform(replaceText(name), closeSoftKeyboard())
        onView(withId(R.id.btnSave)).perform(click())
    }

    private fun delete(name: String) {
        val description = ApplicationProvider.getApplicationContext<QuizApplication>().getString(
            R.string.reference_delete_description,
            name
        )
        onView(withContentDescription(description)).perform(click())
        onView(withText(R.string.action_delete)).perform(click())
    }

    /** Убирает языки, которые могли остаться после прерванного теста. */
    private fun deleteTestLanguages() = runBlocking {
        val languages = ApplicationProvider.getApplicationContext<QuizApplication>().container.database.languageDao()
        languages.getAll().filter { it.name == NAME || it.name == RENAMED }.forEach { languages.deleteById(it.id) }
    }

    private companion object {
        const val NAME = "Язык для проверки"
        const val RENAMED = "Новое название"
    }
}
