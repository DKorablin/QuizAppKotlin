package com.dkorablin.quizapp

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.hasSibling
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.dkorablin.quizapp.ui.MainActivity
import java.io.File
import kotlinx.coroutines.runBlocking
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Импорт теста из файла. На выбор файла отвечает [picker], остальное работает по-настоящему. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 26)
class TestImportTest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private val application = ApplicationProvider.getApplicationContext<QuizApplication>()
    private val database = application.container.database
    private val file = File(application.cacheDir, "import.json")

    /** Возвращает [file] или отказ от выбора, если файла нет. */
    private val picker = object : Instrumentation.ActivityMonitor() {
        override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? = when {
            intent.action != Intent.ACTION_OPEN_DOCUMENT -> null
            file.exists() -> Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            else -> Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
        }
    }

    @Before
    fun setUp() {
        cleanUp()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        InstrumentationRegistry.getInstrumentation().addMonitor(picker)
        loginAs("teacher")
        onView(withId(R.id.btnManage)).perform(click())
        openImport()
    }

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().removeMonitor(picker)
        scenario.close()
        cleanUp()
    }

    @Test
    fun brokenFileShowsErrorAndIsNotImported() {
        onView(withId(R.id.btnPick)).perform(click())
        onView(withId(R.id.tvError)).check(matches(not(isDisplayed())))

        file.writeText(json(TITLE, "Один", answer = " "))
        onView(withId(R.id.btnPick)).perform(click())
        val reason = application.getString(R.string.error_accepted_answers_empty)
        waitFor(allOf(withId(R.id.tvError), withText(containsString("Вопрос 1: $reason"))))
        onView(withId(R.id.btnImport)).check(matches(not(isDisplayed())))
        assertNull(find())

        // Глубокая вложенность переполняет стек разбора, но не роняет приложение.
        file.writeText("[".repeat(500_000))
        onView(withId(R.id.btnPick)).perform(click())
        waitFor(allOf(withId(R.id.tvError), withText(containsString(application.getString(R.string.error_invalid_json)))))
    }

    @Test
    fun newTestIsImportedAsDraftAndThenReplaced() {
        file.writeText(json(TITLE, "Один"))
        onView(withId(R.id.btnPick)).perform(click())
        waitFor(allOf(withId(R.id.tvTitle), withText(TITLE)))
        onView(withId(R.id.btnImport)).perform(scrollTo(), click())
        waitFor(withText(R.string.test_error_topic))
        onView(withId(R.id.etTopic)).perform(scrollTo(), click())
        onView(withText(TOPIC)).inRoot(isPlatformPopup()).perform(click())
        // Файл и тему хранит ViewModel, поэтому пересоздание экрана их не сбрасывает.
        scenario.recreate()
        waitFor(allOf(withId(R.id.etTopic), withText(TOPIC)))
        onView(withId(R.id.btnImport)).perform(scrollTo(), click())
        waitFor(withText(R.string.import_done_new))
        waitForDraft(TITLE)
        val id = checkNotNull(find()).id

        openImport()
        file.writeText(json(RENAMED, "Один", "Два"))
        onView(withId(R.id.btnPick)).perform(click())
        waitFor(withText(application.getString(R.string.import_note_replace, TITLE)))
        onView(withId(R.id.tilTopic)).check(matches(not(isDisplayed())))
        onView(withText(R.string.import_replace)).perform(scrollTo(), click())
        waitFor(withText(R.string.import_done_replaced))
        waitForDraft(RENAMED)
        assertEquals(id, find()?.id)
        assertEquals(2, runBlocking { database.questionDao().getByTest(id) }.size)
    }

    private fun openImport() {
        waitFor(withId(R.id.btnImport))
        onView(withId(R.id.btnImport)).perform(click())
        waitFor(withId(R.id.btnPick))
    }

    private fun waitForDraft(title: String) {
        waitFor(withId(R.id.rvItems))
        waitFor(withText("HTML: основы разметки"))
        onView(withId(R.id.rvItems)).perform(RecyclerViewActions.scrollTo<ViewHolder>(hasDescendant(withText(title))))
        waitFor(allOf(withId(R.id.tvStatus), withText(R.string.status_draft), hasSibling(withText(title))))
    }

    private fun find() = runBlocking { database.testDao().findByExternalId(ID) }

    private fun cleanUp() {
        file.delete()
        find()?.let { runBlocking { database.testDao().deleteById(it.id) } }
    }

    private fun json(title: String, vararg questions: String, answer: String = "push"): String {
        val items = questions.joinToString { """{"text":"$it","acceptedAnswers":["$answer"]}""" }
        return """{"schemaVersion":1,"id":"$ID","title":"$title","timeLimitSeconds":90,"passPercent":50,"questions":[$items]}"""
    }

    private companion object {
        const val ID = "espresso-import"
        const val TITLE = "Тест из файла"
        const val RENAMED = "Тест из нового файла"
        const val TOPIC = "Основы HTML"
    }
}
