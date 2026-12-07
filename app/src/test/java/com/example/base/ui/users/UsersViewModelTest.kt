package com.example.base.ui.users

import androidx.lifecycle.ViewModelStore
import com.example.base.domain.model.User
import com.example.base.domain.repository.UserRepository
import com.example.base.domain.usecase.GetUsersUseCase
import com.example.base.domain.usecase.base.PageResult
import com.example.base.shared.error.AppException
import com.example.base.shared.error.DefaultErrorMapper
import com.example.base.shared.result.Result
import com.example.base.testing.retainForCleanup
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class UsersViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val requests = mutableListOf<Int>()
    private var response: suspend (Int) -> Result<PageResult<User>> = { page ->
        Result.Success(
            PageResult(
                listOf(User(page, "User $page", "user$page", "user$page@example.com", null, null)),
                page,
                20,
                page < 2
            )
        )
    }
    private val repository = object : UserRepository {
        override suspend fun getUsers(page: Int, pageSize: Int): Result<PageResult<User>> {
            requests += page
            return response(page)
        }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun createModel() = UsersViewModel(
        GetUsersUseCase(repository, dispatcher),
        DefaultErrorMapper
    ).also { store.retainForCleanup("users", it) }

    @Test
    fun `initial load exposes the first page`() = runTest(dispatcher) {
        val model = createModel()
        assertEquals(UsersUiState.Loading, model.uiState.value)
        advanceUntilIdle()
        val state = assertIs<UsersUiState.Success>(model.uiState.value)
        assertEquals(listOf(1), requests)
        assertEquals(1, state.page)
        assertEquals(listOf(1), state.users.map { it.id })
    }

    @Test
    fun `pagination appends and stops after the final page`() = runTest(dispatcher) {
        val model = createModel()
        advanceUntilIdle()
        model.loadNextPage()
        model.loadNextPage()
        advanceUntilIdle()
        val state = assertIs<UsersUiState.Success>(model.uiState.value)
        assertEquals(listOf(1, 2), state.users.map { it.id })
        assertFalse(state.hasNext)
        assertFalse(state.isLoadingMore)
        model.loadNextPage()
        advanceUntilIdle()
        assertEquals(listOf(1, 2), requests)
    }

    @Test
    fun `pagination failure preserves the current page and allows retry`() = runTest(dispatcher) {
        val model = createModel()
        advanceUntilIdle()
        val successfulResponse = response
        response = { Result.Failure(AppException.UnknownError()) }
        model.loadNextPage()
        advanceUntilIdle()
        val state = assertIs<UsersUiState.Success>(model.uiState.value)
        assertEquals(1, state.page)
        assertFalse(state.isLoadingMore)
        response = successfulResponse
        model.loadNextPage()
        advanceUntilIdle()
        assertEquals(listOf(1, 2, 2), requests)
        assertEquals(2, assertIs<UsersUiState.Success>(model.uiState.value).page)
    }

    @Test
    fun `refresh cancels an in flight next page before replacing the list`() = runTest(dispatcher) {
        val model = createModel()
        advanceUntilIdle()
        val waitingPage = CompletableDeferred<Result<PageResult<User>>>()
        val successfulResponse = response
        var pageCancelled = false
        response = { page ->
            if (page == 2) {
                try {
                    waitingPage.await()
                } finally {
                    pageCancelled = true
                }
            } else {
                successfulResponse(page)
            }
        }
        model.loadNextPage()
        runCurrent()
        assertTrue(assertIs<UsersUiState.Success>(model.uiState.value).isLoadingMore)
        model.loadUsers()
        advanceUntilIdle()
        assertTrue(pageCancelled)
        assertEquals(listOf(1, 2, 1), requests)
        assertEquals(listOf(1), assertIs<UsersUiState.Success>(model.uiState.value).users.map { it.id })
    }

    @Test
    fun `initial failure becomes an error and refresh recovers`() = runTest(dispatcher) {
        val successfulResponse = response
        response = { Result.Failure(AppException.UnknownError()) }
        val model = createModel()
        advanceUntilIdle()
        assertIs<UsersUiState.Error>(model.uiState.value)
        response = successfulResponse
        model.loadUsers()
        advanceUntilIdle()
        assertIs<UsersUiState.Success>(model.uiState.value)
    }
}
