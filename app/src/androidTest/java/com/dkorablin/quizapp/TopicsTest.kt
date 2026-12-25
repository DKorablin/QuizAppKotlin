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
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.hasSibling
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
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

/** Сквозные сценарии справочника тем под преподавателем. */
@RunWith(AndroidJUnit4::class)
class TopicsTest {
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        deleteTestTopics()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        openReference(R.id.cardTopics)
        waitFor(withText(USED_TOPIC))
    }

    @After
    fun tearDown() {
        scenario.close()
        deleteTestTopics()
    }

    @Test
    fun topicIsAddedMovedToAnotherLanguageAndDeleted() {
        onView(withId(R.id.btnAdd)).perform(click())
        onView(withId(R.id.etName)).perform(replaceText(NAME), closeSoftKeyboard())
        selectLanguage("Kotlin")
        // Язык и название хранит ViewModel, поэтому поворот их не сбрасывает.
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(allOf(withId(R.id.etLanguage), withText("Kotlin")))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(allOf(withId(R.id.etName), withText(NAME)))
        onView(withId(R.id.btnSave)).perform(click())
        waitFor(topicDetails("Kotlin"))

        onView(withText(NAME)).perform(click())
        waitFor(allOf(withId(R.id.etLanguage), withText("Kotlin")))
        selectLanguage("HTML")
        onView(withId(R.id.btnSave)).perform(click())
        waitFor(topicDetails("HTML"))

        deleteReference(NAME)
        waitFor(withText(R.string.topic_deleted))
        onView(withText(NAME)).check(doesNotExist())
    }

    @Test
    fun topicWithTestsIsNotDeleted() {
        deleteReference(USED_TOPIC)
        waitFor(withText(R.string.topic_in_use))
        onView(withText(USED_TOPIC)).check(matches(isDisplayed()))
    }

    private fun selectLanguage(name: String) {
        waitFor(withId(R.id.etLanguage))
        onView(withId(R.id.etLanguage)).perform(click())
        onView(withText(name)).inRoot(isPlatformPopup()).perform(click())
    }

    /** Строка подробностей темы для проверки: язык [language] и ноль тестов. */
    private fun topicDetails(language: String) = allOf(
        withId(R.id.tvDetails),
        withText(ApplicationProvider.getApplicationContext<QuizApplication>().getString(R.string.topic_details, language, 0)),
        hasSibling(withText(NAME))
    )

    /** Убирает тему, которая могла остаться после прерванного теста. */
    private fun deleteTestTopics() = runBlocking {
        val topics = ApplicationProvider.getApplicationContext<QuizApplication>().container.database.topicDao()
        topics.getAll().filter { it.name == NAME }.forEach { topics.deleteById(it.id) }
    }

    private companion object {
        const val NAME = "Тема для проверки"
        const val USED_TOPIC = "Основы Kotlin"
    }
}
