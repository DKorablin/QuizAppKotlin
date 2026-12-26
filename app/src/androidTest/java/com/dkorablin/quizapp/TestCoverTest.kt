package com.dkorablin.quizapp

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.hasSibling
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.ui.MainActivity
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.runBlocking
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.CoreMatchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Съёмка и выбор обложки. Вместо камеры и выбора файлов отвечает [FakeCamera], файл передаётся через настоящий FileProvider. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 26)
class TestCoverTest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private val application = ApplicationProvider.getApplicationContext<QuizApplication>()
    private val tests = application.container.database.testDao()
    private val camera = FakeCamera()
    private var testId = 0L

    @Before
    fun setUp() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        InstrumentationRegistry.getInstrumentation().addMonitor(camera)
        loginAs("teacher")
        waitFor(withText(HTML_TEST))
        testId = runBlocking {
            val sample = checkNotNull(tests.findByExternalId("html-basics"))
            tests.insert(sample.copy(id = 0, externalId = TITLE, title = TITLE, status = TestStatus.DRAFT))
        }
        openForm()
    }

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().removeMonitor(camera)
        scenario.close()
        runBlocking {
            tests.findById(testId)?.coverPath?.let { File(application.filesDir, it).delete() }
            tests.deleteById(testId)
        }
    }

    @Test
    fun cancelledPhotoLeavesFormUntouched() {
        camera.isCancelled = true
        onView(withId(R.id.etTitle)).perform(scrollTo(), replaceText("Другое название"), closeSoftKeyboard())
        takePhoto()
        assertEquals(1, camera.photos.size)
        onView(withId(R.id.btnPhoto)).perform(scrollTo()).check(matches(withText(R.string.cover_take)))
        onView(withId(R.id.ivCover)).check(matches(not(isDisplayed())))
        onView(withId(R.id.etTitle)).check(matches(withText("Другое название")))
    }

    @Test
    fun photoSurvivesRecreationAndIsSavedWithTest() {
        takePhoto()
        waitForCover()
        // Снимок и форму хранит ViewModel, поэтому пересоздание экрана их не сбрасывает.
        scenario.recreate()
        waitForCover()
        onView(withId(R.id.btnSave)).perform(scrollTo(), click())
        waitFor(withId(R.id.rvItems))

        val path = checkNotNull(runBlocking { tests.findById(testId) }?.coverPath)
        assertTrue(File(application.filesDir, path).length() > 0)
        openForm(fromList = false)
        waitForCover()
    }

    @Test
    fun pickedImageIsShownToStudentAndCanBeRemoved() {
        onView(withId(R.id.btnPick)).perform(scrollTo(), click())
        waitForCover()
        onView(withId(R.id.swPublished)).perform(scrollTo(), click())
        runBlocking { copyQuestions() }
        onView(withId(R.id.btnSave)).perform(scrollTo(), click())
        waitFor(withId(R.id.rvItems))
        val cover = File(application.filesDir, checkNotNull(runBlocking { tests.findById(testId) }?.coverPath))
        assertTrue(cover.exists())

        pressBack()
        waitFor(withId(R.id.rvTests))
        onView(withId(R.id.rvTests)).perform(RecyclerViewActions.scrollTo<ViewHolder>(hasDescendant(withText(TITLE))))
        waitFor(allOf(withId(R.id.ivCover), hasSibling(withText(TITLE))))

        openForm()
        waitForCover()
        onView(withId(R.id.btnRemoveCover)).perform(scrollTo(), click())
        onView(withId(R.id.ivCover)).check(matches(not(isDisplayed())))
        onView(withId(R.id.btnSave)).perform(scrollTo(), click())
        waitFor(withId(R.id.rvItems))
        assertNull(runBlocking { tests.findById(testId) }?.coverPath)
        assertFalse(cover.exists())
    }

    /** Без вопросов тест не публикуется, поэтому в него добавляется один вопрос. */
    private suspend fun copyQuestions() {
        val database = application.container.database
        val sample = database.questionDao().getByTest(checkNotNull(tests.findByExternalId("html-basics")).id).first()
        val id = database.questionDao().insert(sample.question.copy(id = 0, testId = testId, position = 1))
        database.optionDao().insertAll(sample.options.map { it.copy(id = 0, questionId = id) })
        database.acceptedAnswerDao().insertAll(sample.acceptedAnswers.map { it.copy(id = 0, questionId = id) })
    }

    private fun openForm(fromList: Boolean = true) {
        if (fromList) onView(withId(R.id.btnManage)).perform(click())
        waitFor(withText(HTML_TEST))
        onView(withId(R.id.rvItems)).perform(RecyclerViewActions.scrollTo<ViewHolder>(hasDescendant(withText(TITLE))))
        onView(withText(TITLE)).perform(click())
        waitFor(allOf(withId(R.id.etTitle), withText(TITLE)))
    }

    /** Нажимает кнопку съёмки и ждёт, пока приложение обратится к камере. */
    private fun takePhoto() {
        onView(withId(R.id.btnPhoto)).perform(scrollTo(), click())
        val deadline = System.currentTimeMillis() + CAMERA_TIMEOUT_MILLIS
        while (camera.photos.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(POLL_MILLIS)
        assertTrue("Приложение не открыло камеру", camera.photos.isNotEmpty())
    }

    private fun waitForCover() {
        waitFor(withId(R.id.tilTopic))
        val deadline = System.currentTimeMillis() + CAMERA_TIMEOUT_MILLIS
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { onView(withId(R.id.ivCover)).perform(scrollTo()) }.isSuccess) return
            Thread.sleep(POLL_MILLIS)
        }
        onView(withId(R.id.ivCover)).perform(scrollTo()).check(matches(isDisplayed()))
    }

    /** Отвечает на выбор файла готовым изображением, на запрос съёмки: записывает снимок по переданному адресу или сообщает об отказе. */
    private inner class FakeCamera : Instrumentation.ActivityMonitor() {
        val photos: MutableList<Uri> = java.util.concurrent.CopyOnWriteArrayList()
        var isCancelled = false

        @Suppress("DEPRECATION") // вариант getParcelableExtra с классом появился только в API 33
        override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
            if (intent.action == Intent.ACTION_OPEN_DOCUMENT) {
                return Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(newImage())))
            }
            if (intent.action != MediaStore.ACTION_IMAGE_CAPTURE) return null
            val uri = checkNotNull(intent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT))
            photos += uri
            if (isCancelled) return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            checkNotNull(application.contentResolver.openOutputStream(uri)).use(::writeImage)
            return Instrumentation.ActivityResult(Activity.RESULT_OK, null)
        }

        private fun newImage() = File(application.cacheDir, "picked.jpg").apply { outputStream().use(::writeImage) }

        private fun writeImage(output: OutputStream) {
            Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, output)
        }
    }

    private companion object {
        const val TITLE = "Тест с обложкой"
        const val HTML_TEST = "HTML: основы разметки"
        const val CAMERA_TIMEOUT_MILLIS = 8_000L
        const val POLL_MILLIS = 250L
    }
}
