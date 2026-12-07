package com.example.base.data.api.practice.auth

import com.example.base.domain.model.AuthUser
import com.example.base.domain.model.SessionInfo
import com.example.base.domain.model.TokenPair
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Thread-safe token and session storage holding reactive [SessionInfo] state.
 */
class TokenStorage(initialSession: SessionInfo? = null) {
    private val mutableSession = MutableStateFlow<SessionInfo?>(initialSession)
    val sessionFlow: StateFlow<SessionInfo?> = mutableSession.asStateFlow()

    @Synchronized
    fun getSession(): SessionInfo? = mutableSession.value

    @Synchronized
    fun getAccessToken(): String? = mutableSession.value?.tokens?.accessToken

    @Synchronized
    fun getRefreshToken(): String? = mutableSession.value?.tokens?.refreshToken

    @Synchronized
    fun saveSession(session: SessionInfo) {
        mutableSession.value = session
    }

    @Synchronized
    fun updateTokens(tokens: TokenPair) {
        val current = mutableSession.value
        if (current != null) {
            mutableSession.value = current.copy(tokens = tokens)
        } else {
            mutableSession.value = SessionInfo(
                user = AuthUser(id = "", email = "", name = "", role = ""),
                tokens = tokens
            )
        }
    }

    @Synchronized
    fun clearSession() {
        mutableSession.value = null
    }
}
