package com.dkorablin.quizapp.ui.users

import com.dkorablin.quizapp.data.db.entity.UserRole
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.NewUser
import com.dkorablin.quizapp.data.repository.UserRepository
import com.dkorablin.quizapp.data.repository.UserSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Проверяет список и форму создания пользователей. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserViewModelsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeRepository()

    private class FakeRepository : UserRepository {
        val users = MutableStateFlow(listOf(UserSummary(1, "admin", "Администратор", UserRole.ADMIN)))
        val created = mutableListOf<NewUser>()
        var listFails = false
        var answer: suspend () -> ChangeResult = { ChangeResult.DONE }

        override fun observeAll(): Flow<List<UserSummary>> = if (listFails) flow { error("база недоступна") } else users

        override suspend fun create(user: NewUser): ChangeResult {
            created += user
            return answer()
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `список показывает пользователей, после сбоя загружается повторно`() {
        repository.listFails = true
        val viewModel = UsersViewModel(repository)
        assertEquals(UsersState(isLoading = false, loadFailed = true), viewModel.state.value)
        repository.listFails = false
        viewModel.load()
        assertEquals(UsersState(isLoading = false, users = repository.users.value), viewModel.state.value)
    }

    @Test
    fun `пользователь создаётся с выбранной ролью и очищенными полями`() = runTest(dispatcher) {
        val viewModel = filledForm()
        viewModel.setRole(UserRole.TEACHER)
        viewModel.save()
        assertEquals(ChangeResult.DONE, viewModel.results.first())
        // Пробелы в пароле значимы и не убираются.
        assertEquals(listOf(NewUser("ivanov", "Иванов Иван", UserRole.TEACHER, " secret ")), repository.created)
    }

    @Test
    fun `все ошибки показываются сразу и исчезают по мере исправления`() {
        val viewModel = UserCreateViewModel(repository)
        viewModel.setLogin("иванов")
        viewModel.save()
        val login = UserFormError.LOGIN_INVALID
        val name = UserFormError.NAME_EMPTY
        val password = UserFormError.PASSWORD_SHORT
        assertEquals(setOf(login, name, password), viewModel.state.value.errors)
        viewModel.setLogin("ivanov")
        assertEquals(setOf(name, password), viewModel.state.value.errors)
        viewModel.setFullName("Иванов")
        assertEquals(setOf(password), viewModel.state.value.errors)
        viewModel.setPassword("secret1")
        assertTrue(viewModel.state.value.errors.isEmpty())
        assertTrue(repository.created.isEmpty())
    }

    @Test
    fun `занятый логин показан у поля, сбой базы приходит сообщением`() = runTest(dispatcher) {
        val viewModel = filledForm()
        repository.answer = { ChangeResult.DUPLICATE }
        viewModel.save()
        assertEquals(setOf(UserFormError.LOGIN_DUPLICATE), viewModel.state.value.errors)

        repository.answer = { error("база недоступна") }
        viewModel.setLogin("petrov")
        viewModel.save()
        assertEquals(ChangeResult.FAILED, viewModel.results.first())
        assertEquals("petrov", viewModel.state.value.login)
    }

    @Test
    fun `повторное нажатие во время сохранения игнорируется`() {
        val answer = CompletableDeferred<ChangeResult>()
        repository.answer = { answer.await() }
        val viewModel = filledForm()
        repeat(2) { viewModel.save() }
        assertTrue(viewModel.state.value.isBusy)
        assertEquals(1, repository.created.size)
        answer.complete(ChangeResult.DONE)
    }

    private fun filledForm() = UserCreateViewModel(repository).apply {
        setLogin(" ivanov ")
        setFullName(" Иванов   Иван ")
        setPassword(" secret ")
    }
}
