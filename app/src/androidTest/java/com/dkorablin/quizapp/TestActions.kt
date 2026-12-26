package com.dkorablin.quizapp

import android.view.View
import androidx.annotation.IdRes
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.DrawerActions
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.dkorablin.quizapp.auth.PasswordHasher
import kotlinx.coroutines.runBlocking
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.Matcher

private const val TIMEOUT_WAIT_MILLIS = 8_000L
private const val POLL_MILLIS = 250L

/** Ждёт появления элемента: Espresso не знает о фоновой работе с базой и проверке пароля. */
fun waitFor(matcher: Matcher<View>) {
    val deadline = System.currentTimeMillis() + TIMEOUT_WAIT_MILLIS
    while (System.currentTimeMillis() < deadline) {
        if (runCatching { onView(matcher).check(matches(isDisplayed())) }.isSuccess) return
        Thread.sleep(POLL_MILLIS)
    }
    onView(matcher).check(matches(isDisplayed()))
}

/** Заполняет форму входа и нажимает "Войти". */
fun submitLogin(login: String, password: String) {
    onView(withId(R.id.etLogin)).perform(replaceText(login))
    onView(withId(R.id.etPassword)).perform(replaceText(password), closeSoftKeyboard())
    onView(withId(R.id.btnLogin)).perform(click())
}

/** Входит под пользователем [login] и ждёт список тестов. В стартовой базе пароль совпадает с логином. */
fun loginAs(login: String, password: String = login) {
    submitLogin(login, password)
    waitFor(withId(R.id.rvTests))
}

/** Выходит из учётной записи через боковое меню; открыт должен быть экран верхнего уровня. */
fun logoutFromMenu() {
    onView(withId(R.id.drawerLayout)).perform(DrawerActions.open())
    onView(allOf(withText(R.string.menu_logout), isDescendantOfA(withId(R.id.navigationView)))).perform(click())
    waitFor(withId(R.id.etLogin))
}

/** Нажимает карточку теста [title] в списке для прохождения. */
fun openTest(title: String) {
    // Нажатие по центру карточки попало бы в описание (оно разворачивается), поэтому нажимаем на название.
    onView(withId(R.id.rvTests)).perform(RecyclerViewActions.scrollTo<ViewHolder>(hasDescendant(withText(title))))
    onView(withText(title)).perform(click())
}

/** Входит под преподавателем и открывает справочник, карточка которого имеет идентификатор [cardId]. */
fun openReference(@IdRes cardId: Int) {
    loginAs("teacher")
    onView(withId(R.id.drawerLayout)).perform(DrawerActions.open())
    onView(allOf(withText(R.string.menu_references), isDescendantOfA(withId(R.id.navigationView)))).perform(click())
    onView(withId(cardId)).perform(click())
}

/** Нажимает кнопку удаления записи справочника [name] и подтверждает удаление. */
fun deleteReference(name: String) {
    val application = ApplicationProvider.getApplicationContext<QuizApplication>()
    onView(withContentDescription(application.getString(R.string.reference_delete_description, name))).perform(click())
    onView(withText(R.string.action_delete)).perform(click())
}

/** Задаёт пароль пользователя [login] прямо в базе приложения. */
fun setPassword(login: String, password: String, mustChange: Boolean) = runBlocking {
    val users = ApplicationProvider.getApplicationContext<QuizApplication>().container.database.userDao()
    val hash = PasswordHasher().hash(password)
    users.updatePassword(checkNotNull(users.findByLogin(login)).user.id, hash.hash, hash.salt, mustChange)
}
