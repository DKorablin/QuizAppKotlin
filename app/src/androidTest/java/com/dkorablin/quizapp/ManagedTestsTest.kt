package com.dkorablin.quizapp

import android.content.pm.ActivityInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.hasSibling
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.CoreMatchers.not
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Сквозные сценарии списка тестов преподавателя. */
@RunWith(AndroidJUnit4::class)
class ManagedTestsTest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private val database = ApplicationProvider.getApplicationContext<QuizApplication>().container.database

    @Before
    fun setUp() {
        deleteDraft()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario.close()
        deleteDraft()
    }

    @Test
    fun studentHasNoAccessToManagement() {
        loginAs("student")
        onView(withId(R.id.btnManage)).check(matches(not(isDisplayed())))
    }

    @Test
    fun teacherFiltersTestsByTopicAndDeletesDraft() {
        loginAs("teacher")
        waitFor(withText(KOTLIN_TEST))
        addDraft()
        // Черновик виден только в ведении тестов, а не в списке для прохождения.
        onView(withText(DRAFT)).check(doesNotExist())
        onView(withId(R.id.btnManage)).perform(click())
        waitFor(allOf(withId(R.id.tvStatus), withText(R.string.status_published), hasSibling(withText(KOTLIN_TEST))))

        onView(withId(R.id.etTopic)).perform(click())
        onView(withText(DRAFT_TOPIC)).inRoot(isPlatformPopup()).perform(click())
        waitFor(allOf(withId(R.id.tvStatus), withText(R.string.status_draft), hasSibling(withText(DRAFT))))
        onView(withText(KOTLIN_TEST)).check(doesNotExist())

        // Фильтр хранит ViewModel, поэтому поворот его не сбрасывает.
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(allOf(withId(R.id.etTopic), withText(DRAFT_TOPIC)))
        onView(withText(KOTLIN_TEST)).check(doesNotExist())
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(withText(DRAFT))

        deleteReference(DRAFT)
        waitFor(withText(R.string.test_deleted))
        onView(withText(DRAFT)).check(doesNotExist())

        pressBack()
        waitFor(withId(R.id.rvTests))
    }

    /** Добавляет черновик преподавателя: формы теста пока нет. */
    private fun addDraft() = runBlocking {
        val sample = checkNotNull(database.testDao().findByExternalId("html-basics"))
        database.testDao().insert(sample.copy(id = 0, externalId = DRAFT_ID, title = DRAFT, status = TestStatus.DRAFT))
    }

    /** Убирает черновик, который мог остаться после прерванного теста. */
    private fun deleteDraft() = runBlocking {
        val tests = database.testDao()
        tests.findByExternalId(DRAFT_ID)?.let { tests.deleteById(it.id) }
    }

    private companion object {
        const val DRAFT_ID = "espresso-draft"
        const val DRAFT = "Черновик для проверки"
        const val DRAFT_TOPIC = "Основы HTML"
        const val KOTLIN_TEST = "Kotlin: основы языка"
    }
}
