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
import org.junit.Assert.assertNull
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

        val changes = mutableListOf<Any>()

        override suspend fun find(id: Long): UserSummary? = users.value.find { it.id == id }

        override suspend fun updateAccess(id: Long, role: UserRole, isBlocked: Boolean): ChangeResult {
            changes += Triple(id, role, isBlocked)
            return answer()
        }

        override suspend fun resetPassword(id: Long, password: String): ChangeResult {
            changes += id to password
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

    @Test
    fun `роль и блокировка сохраняются вместе`() = runTest(dispatcher) {
        val viewModel = UserEditViewModel(repository, userId = 1, canRestrict = true)
        assertEquals(UserEditState(repository.users.value.single(), UserRole.ADMIN, isBusy = false), viewModel.state.value)
        viewModel.setRole(UserRole.TEACHER)
        viewModel.setBlocked(true)
        viewModel.save()
        assertEquals(UserEditEvent.Saved, viewModel.events.first())
        assertEquals(listOf<Any>(Triple(1L, UserRole.TEACHER, true)), repository.changes)

        repository.answer = { error("база недоступна") }
        viewModel.save()
        assertEquals(UserEditEvent.Rejected(ChangeResult.FAILED), viewModel.events.first())
    }

    @Test
    fun `своя учётная запись не меняется, отсутствующая не открывается`() = runTest(dispatcher) {
        val own = UserEditViewModel(repository, userId = 1, canRestrict = false)
        own.save()
        val missing = UserEditViewModel(repository, userId = 9, canRestrict = true)
        assertEquals(UserEditEvent.Rejected(ChangeResult.NOT_FOUND), missing.events.first())
        missing.save()
        missing.startPasswordReset()
        assertNull(missing.passwordReset.value)
        assertTrue(repository.changes.isEmpty())
    }

    @Test
    fun `сброс пароля проверяет длину и закрывает диалог`() = runTest(dispatcher) {
        val viewModel = UserEditViewModel(repository, userId = 1, canRestrict = true)
        viewModel.resetPassword("secret1")
        viewModel.startPasswordReset()
        viewModel.resetPassword("12345")
        assertEquals(PasswordResetState(isTooShort = true), viewModel.passwordReset.value)
        viewModel.cancelPasswordReset()
        assertNull(viewModel.passwordReset.value)
        assertTrue(repository.changes.isEmpty())

        viewModel.startPasswordReset()
        viewModel.resetPassword("secret1")
        assertEquals(UserEditEvent.PasswordReset, viewModel.events.first())
        assertNull(viewModel.passwordReset.value)
        assertEquals(listOf<Any>(1L to "secret1"), repository.changes)
    }

    private fun filledForm() = UserCreateViewModel(repository).apply {
        setLogin(" ivanov ")
        setFullName(" Иванов   Иван ")
        setPassword(" secret ")
    }
}
