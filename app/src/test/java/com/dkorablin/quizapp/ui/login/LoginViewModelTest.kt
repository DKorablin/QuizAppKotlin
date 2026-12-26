package com.dkorablin.quizapp.ui.login

import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.auth.AuthRepository
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.auth.LoginResult
import com.dkorablin.quizapp.core.time.Clock
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Проверяет состояния экрана входа. */
@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val holder = SessionHolder(Clock { 0L })
    private val repository = FakeRepository()
    private val viewModel by lazy { LoginViewModel(repository, holder) }
    private val student = CurrentUser(1, "student", "Студент", UserRole.STUDENT)

    private class FakeRepository : AuthRepository {
        val calls = mutableListOf<Pair<String, String>>()
        var answer: suspend () -> LoginResult = { LoginResult.WrongCredentials }

        override suspend fun login(login: String, password: String): LoginResult {
            calls += login to password
            return answer()
        }

        val changes = mutableListOf<Pair<Long, String>>()
        var changeAnswer: suspend () -> Boolean = { true }

        override suspend fun changePassword(userId: Long, newPassword: String): Boolean {
            changes += userId to newPassword
            return changeAnswer()
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `успешный вход запоминает пользователя и открывает список`() = runTest(dispatcher) {
        repository.answer = { LoginResult.Success(student) }
        viewModel.login(" student ", " пароль ")
        viewModel.loggedIn.first()
        assertEquals(student, holder.user.value)
        assertEquals(LoginUiState(), viewModel.state.value)
        // Пробелы убираются только у логина.
        assertEquals(listOf("student" to " пароль "), repository.calls)
    }

    @Test
    fun `пустые поля не доходят до базы`() {
        viewModel.login("  ", "пароль")
        assertEquals(LoginError.EMPTY_LOGIN, viewModel.state.value.error)
        viewModel.login("student", "")
        assertEquals(LoginError.EMPTY_PASSWORD, viewModel.state.value.error)
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun `отказ и сбой базы показывают ошибку, пользователь не меняется`() {
        val cases = mapOf<LoginError, suspend () -> LoginResult>(
            LoginError.WRONG_CREDENTIALS to { LoginResult.WrongCredentials },
            LoginError.BLOCKED to { LoginResult.Blocked },
            LoginError.FAILED to { error("база недоступна") }
        )
        cases.forEach { (error, answer) ->
            repository.answer = answer
            viewModel.login("student", "пароль")
            assertEquals(LoginUiState(error = error), viewModel.state.value)
            assertNull(holder.user.value)
        }
    }

    @Test
    fun `до смены пароля пользователь не входит`() = runTest(dispatcher) {
        loginWithPasswordChange()
        assertNull(holder.user.value)
        assertEquals(PasswordChangeState(), viewModel.passwordChange.value)

        viewModel.changePassword("secret1", "secret1")
        viewModel.loggedIn.first()
        assertEquals(student, holder.user.value)
        assertNull(viewModel.passwordChange.value)
        assertEquals(listOf(student.id to "secret1"), repository.changes)
    }

    @Test
    fun `короткий пароль и несовпадение не доходят до базы`() {
        loginWithPasswordChange()
        listOf("12345", "       ").forEach {
            viewModel.changePassword(it, it)
            assertEquals(PasswordChangeState(error = PasswordChangeError.TOO_SHORT), viewModel.passwordChange.value)
        }
        viewModel.changePassword("secret1", "secret2")
        assertEquals(PasswordChangeState(error = PasswordChangeError.MISMATCH), viewModel.passwordChange.value)
        assertTrue(repository.changes.isEmpty())
    }

    @Test
    fun `прежний пароль и сбой базы оставляют диалог открытым`() {
        loginWithPasswordChange()
        val cases = mapOf<PasswordChangeError, suspend () -> Boolean>(
            PasswordChangeError.SAME_AS_CURRENT to { false },
            PasswordChangeError.FAILED to { error("база недоступна") }
        )
        cases.forEach { (error, answer) ->
            repository.changeAnswer = answer
            viewModel.changePassword("secret1", "secret1")
            assertEquals(PasswordChangeState(error = error), viewModel.passwordChange.value)
            assertNull(holder.user.value)
        }
    }

    @Test
    fun `после отмены вход не выполнен и сменить пароль нельзя`() {
        loginWithPasswordChange()
        viewModel.cancelPasswordChange()
        viewModel.changePassword("secret1", "secret1")
        assertNull(viewModel.passwordChange.value)
        assertNull(holder.user.value)
        assertTrue(repository.changes.isEmpty())
    }

    private fun loginWithPasswordChange() {
        repository.answer = { LoginResult.Success(student.copy(mustChangePassword = true)) }
        viewModel.login("student", "student")
    }

    @Test
    fun `повторное нажатие во время проверки игнорируется`() {
        val answer = CompletableDeferred<LoginResult>()
        repository.answer = { answer.await() }
        repeat(2) { viewModel.login("student", "пароль") }
        assertTrue(viewModel.state.value.isLoading)
        assertEquals(1, repository.calls.size)
        answer.complete(LoginResult.Success(student))
        assertEquals(LoginUiState(), viewModel.state.value)
    }
}
