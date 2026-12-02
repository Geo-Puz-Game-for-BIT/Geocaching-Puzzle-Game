package com.bitse.geotreasure.data.remote

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class AccountApiTest {
    @Test
    fun missingBaseUrl_returnsConfigurationErrorBeforeBuildingAnyRequest() {
        val missing=AccountApi("")
        val calls=listOf<() -> Unit>(
            {missing.login("campus_player","password-123")},
            {missing.register("campus_player","password-123")},
            {missing.session("unused")},
            {missing.logout("unused")},
        )
        calls.forEach { call ->
            val error=assertThrows(AccountApiException::class.java){call()}
            assertEquals("NOT_CONFIGURED",error.code)
        }
    }
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun api(): AccountApi = AccountApi(
        baseUrl = server.url("/api/v1").toString(),
        client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build(),
    )

    private fun authJson(token: String = "token_1") = """
        {
          "requestId": "req_1",
          "data": {
            "token": "$token",
            "session": {"id": "ses_1", "issuedAt": "2026-12-02T08:00:00Z"},
            "user": {"id": "usr_1", "username": "campus_player", "role": "USER"}
          }
        }
    """.trimIndent()

    @Test
    fun register_postsCredentialsAndReturnsSession() {
        server.enqueue(MockResponse().setResponseCode(201).setBody(authJson()))

        val result = api().register("campus_player", "password-123")

        assertEquals("token_1", result.token)
        assertEquals("ses_1", result.session.id)
        assertEquals("usr_1", result.user.id)
        val request = server.takeRequest()
        assertEquals("/api/v1/auth/register", request.path)
        assertEquals(
            """{"username":"campus_player","password":"password-123"}""",
            request.body.readUtf8(),
        )
    }

    @Test
    fun login_returnsReplacementSession() {
        server.enqueue(MockResponse().setResponseCode(200).setBody(authJson("token_2")))

        val result = api().login("campus_player", "password-123")

        assertEquals("token_2", result.token)
        assertEquals("/api/v1/auth/login", server.takeRequest().path)
    }

    @Test
    fun session_usesBearerTokenAndReturnsAccount() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "requestId": "req_1",
                  "data": {
                    "session": {"id": "ses_1", "issuedAt": "2026-12-02T08:00:00Z"},
                    "user": {"id": "usr_1", "username": "campus_player", "role": "USER"}
                  }
                }
                """.trimIndent(),
            ),
        )

        val result = api().session("token_1")

        assertEquals("usr_1", result.user.id)
        assertEquals("ses_1", result.session.id)
        val request = server.takeRequest()
        assertEquals("/api/v1/auth/session", request.path)
        assertEquals("Bearer token_1", request.getHeader("Authorization"))
    }

    @Test
    fun logout_accepts204WithoutBody() {
        server.enqueue(MockResponse().setResponseCode(204))

        api().logout("token_1")

        val request = server.takeRequest()
        assertEquals("/api/v1/auth/logout", request.path)
        assertEquals("Bearer token_1", request.getHeader("Authorization"))
    }

    @Test
    fun login_surfacesServerErrorCode() {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody(
                """{"requestId":"req_1","error":{"code":"AUTH_INVALID_CREDENTIALS","message":"bad","retryable":false}}""",
            ),
        )

        val error = assertThrows(AccountApiException::class.java) {
            api().login("campus_player", "wrong-password")
        }

        assertEquals("AUTH_INVALID_CREDENTIALS", error.code)
        assertEquals(false, error.retryable)
    }
}
