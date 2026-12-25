package com.dkorablin.quizapp

import android.content.pm.ActivityInfo
import androidx.annotation.StringRes
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.hasSibling
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.ui.MainActivity
import kotlinx.coroutines.flow.first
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

    @Test
    fun teacherCreatesAndEditsTest() {
        loginAs("teacher")
        onView(withId(R.id.btnManage)).perform(click())
        waitFor(withText(KOTLIN_TEST))
        onView(withId(R.id.btnAdd)).perform(click())
        waitFor(withId(R.id.etTitle))
        onView(withId(R.id.btnSave)).perform(scrollTo(), click())
        onView(withText(R.string.test_error_topic)).perform(scrollTo()).check(matches(isDisplayed()))

        onView(withId(R.id.etTopic)).perform(scrollTo(), click())
        onView(withText(DRAFT_TOPIC)).inRoot(isPlatformPopup()).perform(click())
        onView(withId(R.id.etTitle)).perform(scrollTo(), replaceText(DRAFT), closeSoftKeyboard())
        onView(withId(R.id.etPassPercent)).perform(scrollTo(), replaceText("85"), closeSoftKeyboard())
        // Значения хранит ViewModel, поэтому поворот их не сбрасывает.
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitFor(allOf(withId(R.id.etTopic), withText(DRAFT_TOPIC)))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        waitFor(allOf(withId(R.id.etTitle), withText(DRAFT)))
        onView(withId(R.id.btnSave)).perform(scrollTo(), click())
        waitForStatus(DRAFT, R.string.status_draft)

        onView(withText(DRAFT)).perform(click())
        waitFor(allOf(withId(R.id.etTitle), withText(DRAFT)))
        onView(withId(R.id.etPassPercent)).perform(scrollTo()).check(matches(withText("85")))
        onView(withId(R.id.etTitle)).perform(scrollTo(), replaceText(RENAMED), closeSoftKeyboard())
        onView(withId(R.id.btnSave)).perform(scrollTo(), click())
        waitForStatus(RENAMED, R.string.status_draft)
        onView(withText(DRAFT)).check(doesNotExist())
    }

    /** Ждёт в списке тест [title] со статусом [status]; новый тест стоит в конце, поэтому список прокручивается. */
    private fun waitForStatus(title: String, @StringRes status: Int) {
        waitFor(withId(R.id.rvItems))
        waitFor(withText(KOTLIN_TEST))
        onView(withId(R.id.rvItems)).perform(RecyclerViewActions.scrollTo<ViewHolder>(hasDescendant(withText(title))))
        waitFor(allOf(withId(R.id.tvStatus), withText(status), hasSibling(withText(title))))
    }

    /** Добавляет черновик преподавателя в обход формы. */
    private fun addDraft() = runBlocking {
        val sample = checkNotNull(database.testDao().findByExternalId("html-basics"))
        database.testDao().insert(sample.copy(id = 0, externalId = DRAFT_ID, title = DRAFT, status = TestStatus.DRAFT))
    }

    /** Убирает черновик, который мог остаться после прерванного теста. */
    private fun deleteDraft() = runBlocking {
        val tests = database.testDao()
        tests.observeList().first().filter { it.test.title in setOf(DRAFT, RENAMED) }.forEach { tests.deleteById(it.test.id) }
    }

    private companion object {
        const val DRAFT_ID = "espresso-draft"
        const val DRAFT = "Черновик для проверки"
        const val RENAMED = "Переименованный черновик"
        const val DRAFT_TOPIC = "Основы HTML"
        const val KOTLIN_TEST = "Kotlin: основы языка"
    }
}
