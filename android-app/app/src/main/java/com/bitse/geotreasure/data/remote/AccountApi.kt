package com.bitse.geotreasure.data.remote

import com.google.gson.Gson
import com.bitse.geotreasure.data.account.AccountGateway
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class AccountApiException(
    val code: String?,
    val retryable: Boolean,
    override val message: String,
) : Exception(message)

data class AccountUserDto(
    val id: String,
    val username: String,
    val role: String,
)

data class AccountSessionDto(
    val id: String,
    val issuedAt: String,
)

data class AccountAuthResult(
    val token: String,
    val session: AccountSessionDto,
    val user: AccountUserDto,
)

data class AccountCurrentSession(
    val session: AccountSessionDto,
    val user: AccountUserDto,
)

/**
 * Real D account HTTP API. All methods are synchronous and must run on IO.
 */
class AccountApi(
    baseUrl: String,
    private val client: OkHttpClient = defaultClient(),
    private val gson: Gson = Gson(),
) : AccountGateway {
    private val rootUrl = normalizedApiBaseUrl(baseUrl)

    private fun endpoint(path: String): String {
        if (rootUrl.isBlank()) throw AccountApiException("NOT_CONFIGURED", false, "账号服务端地址未配置")
        return "$rootUrl/$path"
    }

    override fun register(username: String, password: String): AccountAuthResult =
        parseAuth(execute(postCredentials(endpoint("auth/register"), username, password)))

    override fun login(username: String, password: String): AccountAuthResult =
        parseAuth(execute(postCredentials(endpoint("auth/login"), username, password)))

    override fun session(token: String): AccountCurrentSession {
        val response = execute(
            Request.Builder()
                .url(endpoint("auth/session"))
                .header("Authorization", "Bearer $token")
                .get()
                .build(),
        )
        return parseOrThrow<SessionEnvelope>(response).data
    }

    override fun logout(token: String) {
        execute(
            Request.Builder()
                .url(endpoint("auth/logout"))
                .header("Authorization", "Bearer $token")
                .post(ByteArray(0).toRequestBody(null))
                .build(),
        )
    }

    private fun postCredentials(
        url: String,
        username: String,
        password: String,
    ): Request {
        val json = gson.toJson(LoginRequestDto(username, password))
        return Request.Builder()
            .url(url)
            .post(json.toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    private fun execute(request: Request): String {
        if (rootUrl.isBlank()) {
            throw AccountApiException("NOT_CONFIGURED", false, "账号服务端地址未配置")
        }
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw toException(body, response.code)
                }
                body
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: AccountApiException) {
            throw error
        } catch (error: Exception) {
            throw AccountApiException(
                code = "NETWORK_ERROR",
                retryable = true,
                message = error.message ?: "账号网络请求失败",
            )
        }
    }

    private fun parseAuth(body: String): AccountAuthResult =
        parseOrThrow<AuthEnvelope>(body).data

    private inline fun <reified T> parseOrThrow(body: String): T =
        runCatching { gson.fromJson(body, T::class.java) }
            .getOrElse {
                throw AccountApiException("INVALID_RESPONSE", true, "无法解析账号响应")
            }

    private fun toException(body: String, status: Int): AccountApiException {
        val error = runCatching {
            gson.fromJson(body, AccountErrorEnvelope::class.java).error
        }.getOrNull()
        return AccountApiException(
            code = error?.code ?: "HTTP_$status",
            retryable = error?.retryable ?: (status >= 500),
            message = localizedErrorMessage(
                code = error?.code,
                fallback = error?.message,
                status = status,
            ),
        )
    }

    private fun localizedErrorMessage(code: String?, fallback: String?, status: Int): String =
        when (code) {
            "USERNAME_INVALID" -> "用户名需为 3-20 位，仅可包含字母和数字"
            "PASSWORD_INVALID" -> "密码需为 8-64 位"
            "USERNAME_TAKEN" -> "该用户名已被注册，请更换用户名"
            "AUTH_INVALID_CREDENTIALS" -> "用户名或密码错误"
            "AUTH_SESSION_REPLACED" -> "账号已在其他设备登录，请重新登录"
            "AUTH_SESSION_INVALID", "AUTH_SESSION_LOGGED_OUT" -> "登录状态已失效，请重新登录"
            "INVALID_REQUEST" -> "提交内容不符合要求，请检查后重试"
            else -> fallback ?: "账号请求失败（HTTP $status）"
        }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

private data class LoginRequestDto(
    val username: String,
    val password: String,
)

private data class AuthEnvelope(
    val requestId: String,
    val data: AccountAuthResult,
)

private data class SessionEnvelope(
    val requestId: String,
    val data: AccountCurrentSession,
)

private data class AccountErrorEnvelope(
    val requestId: String?,
    val error: AccountErrorDto?,
)

private data class AccountErrorDto(
    val code: String?,
    val message: String?,
    val retryable: Boolean = false,
)
