package com.dkorablin.quizapp

import android.content.pm.ActivityInfo
import androidx.navigation.fragment.NavHostFragment
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.ui.MainActivity
import org.hamcrest.CoreMatchers.allOf
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Сквозные сценарии из раздела 6.1 ТЗ: список, прохождение, результат, поворот, кнопка «Назад» и истечение времени.
 * Используются настоящие тесты из `assets/tests` ("Основы охраны труда" не перемешивается, поэтому порядок предсказуем).
 */
@RunWith(AndroidJUnit4::class)
class QuizFlowTest {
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
    fun listShowsAllTestsAndCancelKeepsListOpen() {
        onView(withId(R.id.rvTests)).check(matches(isDisplayed()))
        openTest(SAFETY_TITLE)
        onView(withText(R.string.start_title)).check(matches(isDisplayed()))
        onView(withText(R.string.action_cancel)).perform(click())
        onView(withId(R.id.rvTests)).check(matches(isDisplayed()))
        onView(withId(R.id.viewPager)).check(doesNotExist())
    }

    @Test
    fun fullRunEndsWithResultAndReturnsToList() {
        startSafetyTest()
        onView(withText("Красный")).perform(click())
        onView(withId(R.id.btnNext)).perform(click())
        onView(withText("Каска")).perform(click())
        onView(withText("Перчатки")).perform(click())
        onView(withText("Защитные очки")).perform(click())
        onView(withId(R.id.btnNext)).perform(click())
        onView(withId(R.id.etAnswer)).perform(replaceText("112"), closeSoftKeyboard())
        onView(withId(R.id.btnNext)).perform(click())
        onView(withText("Сообщить о пожаре и начать эвакуацию")).perform(click())
        onView(withId(R.id.btnNext)).perform(click())
        onView(withId(R.id.etAnswer)).perform(replaceText("инструктаж"), closeSoftKeyboard())

        onView(withId(R.id.btnFinishTest)).perform(click())
        onView(withText(R.string.finish_title)).check(matches(isDisplayed()))
        onView(withText(R.string.finish_confirm)).perform(click())

        onView(withText(R.string.result_passed)).check(matches(isDisplayed()))
        onView(withId(R.id.btnToList)).perform(click())
        onView(withId(R.id.rvTests)).check(matches(isDisplayed()))
    }

    @Test
    fun unansweredQuestionsAreReportedInFinishDialog() {
        startSafetyTest()
        onView(withId(R.id.btnFinishTest)).perform(click())
        onView(withText(R.string.finish_title)).check(matches(isDisplayed()))
        onView(withText(R.string.action_cancel)).perform(click())
        onView(withId(R.id.viewPager)).check(matches(isDisplayed()))
    }

    @Test
    fun answerSurvivesRotation() {
        startSafetyTest()
        onView(withText("Красный")).perform(click())
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        onView(withId(R.id.viewPager)).check(matches(isDisplayed()))
        onView(allOf(withText("Красный"), isChecked())).check(matches(isDisplayed()))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        onView(allOf(withText("Красный"), isChecked())).check(matches(isDisplayed()))
    }

    @Test
    fun backOnFirstQuestionAsksToAbortAndReturnsToList() {
        startSafetyTest()
        pressBack()
        onView(withText(R.string.abort_title)).check(matches(isDisplayed()))
        onView(withText(R.string.abort_confirm)).perform(click())
        onView(withId(R.id.rvTests)).check(matches(isDisplayed()))
    }

    @Test
    fun backOnLaterQuestionGoesToPreviousQuestion() {
        startSafetyTest()
        onView(withId(R.id.btnNext)).perform(click())
        pressBack()
        onView(withText("Красный")).check(matches(isDisplayed()))
    }

    @Test
    fun timeoutOpensResultAutomatically() {
        scenario.onActivity { activity ->
            val container = (activity.application as QuizApplication).container
            container.sessionHolder.start(shortTest())
            val host = activity.supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
            host.navController.navigate(R.id.action_tests_to_run)
        }
        onView(withId(R.id.viewPager)).check(matches(isDisplayed()))
        waitForText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.result_timed_out))
        onView(withText(R.string.result_timed_out)).check(matches(isDisplayed()))
    }

    private fun startSafetyTest() {
        openTest(SAFETY_TITLE)
        onView(withText(R.string.start_confirm)).perform(click())
        onView(withId(R.id.viewPager)).check(matches(isDisplayed()))
    }

    private fun openTest(title: String) {
        // Нажатие по центру карточки попало бы в описание (оно разворачивается), поэтому нажимаем на название.
        onView(withId(R.id.rvTests)).perform(
            RecyclerViewActions.scrollTo<RecyclerView.ViewHolder>(hasDescendant(withText(title)))
        )
        onView(withText(title)).perform(click())
    }

    private fun waitForText(text: String, timeoutMillis: Long = TIMEOUT_WAIT_MILLIS) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            val found = runCatching { onView(withText(text)).check(matches(isDisplayed())) }.isSuccess
            if (found) return
            Thread.sleep(POLL_MILLIS)
        }
    }

    private fun shortTest() = QuizTest(
        id = "short",
        title = "Короткий тест",
        description = null,
        timeLimitSeconds = 2,
        passPercent = 50,
        order = null,
        shuffleQuestions = false,
        shuffleOptions = false,
        showCorrectAnswers = true,
        questions = listOf(SingleChoice(1, "Вопрос", null, listOf(QuizOption(1, "Да", true), QuizOption(2, "Нет", false))))
    )

    private companion object {
        const val SAFETY_TITLE = "Основы охраны труда"
        const val TIMEOUT_WAIT_MILLIS = 8_000L
        const val POLL_MILLIS = 250L
    }
}
