// Repository failures are mapped to the domain contract; cancellation propagates separately.
@file:Suppress("TooGenericExceptionCaught")

package com.example.base.data.repository

import com.example.base.data.api.DataErrorMapper
import com.example.base.data.api.JsonPlaceholderService
import com.example.base.data.api.requireBody
import com.example.base.data.mapper.UserMapper
import com.example.base.domain.model.User
import com.example.base.domain.repository.UserRepository
import com.example.base.domain.usecase.base.PageResult
import com.example.base.shared.logging.AppLogger
import com.example.base.shared.logging.NoOpLogger
import com.example.base.shared.result.Result
import kotlinx.coroutines.CancellationException

class UserRepositoryImpl(
    private val api: JsonPlaceholderService,
    private val errorMapper: DataErrorMapper,
    private val logger: AppLogger = NoOpLogger
) : UserRepository {
    override suspend fun getUsers(page: Int, pageSize: Int): Result<PageResult<User>> {
        logger.info("Loading users from JSONPlaceholder")
        return try {
            val users = api.getUsers(page, pageSize)
                .requireBody("GET /users")
                .map(UserMapper::map)
            Result.Success(PageResult(users, page, pageSize, users.size == pageSize))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            logger.error("Loading users failed", throwable)
            Result.Failure(errorMapper.map(throwable))
        }
    }
}
