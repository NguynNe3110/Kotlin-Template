package com.example.base.data.integration.rest

import com.example.base.data.api.practice.auth.AuthInterceptor
import com.example.base.data.api.practice.auth.TokenStorage
import com.example.base.domain.model.AuthUser
import com.example.base.domain.model.SessionInfo
import com.example.base.domain.model.TokenPair
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer

class AuthInterceptorCancellationTest {
    @Test
    fun `cancelled refresh propagates without deleting the session or replaying the request`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401).setBody("expired access token"))
            val session = session()
            val storage = TokenStorage(session)
            val cancellation = CancellationException("Refresh cancelled")
            val client = OkHttpClient.Builder()
                .addInterceptor(AuthInterceptor(storage) { throw cancellation })
                .build()

            val failure = assertFailsWith<CancellationException> {
                client.newCall(Request.Builder().url(server.url("/protected")).build()).execute().use { }
            }

            assertSame(cancellation, failure)
            assertEquals(session, storage.getSession())
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun `transport failure during refresh clears the session and returns the unauthorized response`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401).setBody("expired access token"))
            val storage = TokenStorage(session())
            val client = OkHttpClient.Builder()
                .addInterceptor(AuthInterceptor(storage) { throw IOException("Refresh unavailable") })
                .build()

            client.newCall(Request.Builder().url(server.url("/protected")).build()).execute().use { response ->
                assertEquals(401, response.code)
                assertEquals("expired access token", response.body?.string())
            }

            assertNull(storage.getSession())
            assertEquals(1, server.requestCount)
        }
    }

    private fun session() = SessionInfo(
        user = AuthUser("test-user", "test@example.test", "Test User", "USER"),
        tokens = TokenPair("expired-access", "valid-refresh", "Bearer", 60, 3600)
    )
}
