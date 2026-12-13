package com.fuyutsuki.todolist.data.sync

import com.fuyutsuki.todolist.domain.sync.ServerHealth
import com.fuyutsuki.todolist.domain.sync.SyncGateway
import com.fuyutsuki.todolist.domain.sync.SyncPullResponse
import com.fuyutsuki.todolist.domain.sync.SyncResult
import com.fuyutsuki.todolist.domain.sync.SyncSession
import com.fuyutsuki.todolist.domain.sync.SyncTodoPayload
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

@OptIn(ExperimentalSerializationApi::class)
class OkHttpSyncGateway(
  private val client: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .followRedirects(false)
    .build(),
) : SyncGateway {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = true
  }
  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  override suspend fun checkHealth(serverUrl: String): SyncResult<ServerHealth> =
    execute(serverUrl, "health") { _, body -> json.decodeFromString<ServerHealth>(body) }

  override suspend fun register(
    serverUrl: String,
    username: String,
    password: String,
    inviteCode: String?,
  ): SyncResult<SyncSession> =
    execute(serverUrl, "auth/register", body = jsonBody(RegisterRequest(username, password, inviteCode))) { base, body ->
      decodeSession(base, body)
    }

  override suspend fun login(serverUrl: String, username: String, password: String): SyncResult<SyncSession> =
    execute(serverUrl, "auth/login", body = jsonBody(LoginRequest(username, password))) { base, body ->
      decodeSession(base, body)
    }

  override suspend fun logout(serverUrl: String, token: String): SyncResult<Unit> =
    execute(serverUrl, "auth/logout", token, ByteArray(0).toRequestBody()) { _, _ -> Unit }

  override suspend fun sync(
    serverUrl: String,
    token: String,
    cursor: Long,
    changes: List<SyncTodoPayload>,
  ): SyncResult<SyncPullResponse> =
    execute(serverUrl, "sync", token, jsonBody(PushRequest(cursor, changes))) { _, body ->
      json.decodeFromString<SyncPullResponse>(body)
    }

  private inline fun <reified T> jsonBody(data: T): RequestBody =
    json.encodeToString(data).toRequestBody(jsonMediaType)

  private fun decodeSession(base: String, body: String): SyncSession {
    val response = json.decodeFromString<AuthResponse>(body)
    return SyncSession(
      serverUrl = base,
      token = response.token,
      userId = response.userId ?: response.user?.id ?: throw SerializationException("Missing user ID"),
      username = response.username ?: response.user?.username ?: throw SerializationException("Missing username"),
    )
  }

  private suspend fun <T> execute(
    serverUrl: String,
    path: String,
    token: String? = null,
    body: RequestBody? = null,
    decode: (String, String) -> T,
  ): SyncResult<T> = withContext(Dispatchers.IO) {
    val base = normalizeServerUrl(serverUrl)
    if (!base.startsWith("http://") && !base.startsWith("https://")) {
      return@withContext SyncResult.Failure("服务器地址需以 http:// 或 https:// 开头")
    }
    val parsed = base.toHttpUrlOrNull()
    if (parsed == null || parsed.host.isEmpty() || parsed.query != null || parsed.fragment != null ||
      parsed.username.isNotEmpty() || parsed.password.isNotEmpty()
    ) {
      return@withContext SyncResult.Failure("服务器地址格式不正确")
    }

    try {
      val request = Request.Builder().url("$base/api/v1/$path").apply {
        if (body != null) post(body)
        if (token != null) header("Authorization", "Bearer $token")
      }.build()
      client.newCall(request).execute().use { response ->
        val responseBody = response.body?.string().orEmpty()
        if (response.isSuccessful) {
          SyncResult.Success(decode(base, responseBody))
        } else {
          decodeFailure(response.code, responseBody)
        }
      }
    } catch (_: IOException) {
      SyncResult.Failure("无法连接服务器，请检查地址与网络")
    } catch (_: IllegalArgumentException) {
      SyncResult.Failure("服务器返回的数据格式不正确")
    }
  }

  private fun decodeFailure(status: Int, body: String): SyncResult.Failure {
    val error = try {
      json.parseToJsonElement(body) as? JsonObject
    } catch (_: SerializationException) {
      null
    }
    val code = error?.get("code").stringValue()
      ?: (error?.get("error") as? JsonObject)?.get("code").stringValue()
      ?: error?.get("error").stringValue()
      ?: when (status) {
        401 -> "unauthorized"
        429 -> "rate_limited"
        else -> null
      }
    val message = when (code) {
      "registration_disabled" -> "服务端已关闭注册"
      "invalid_invite_code" -> "邀请码不正确"
      "username_taken" -> "该用户名已被占用"
      "invalid_credentials" -> "用户名或密码错误"
      "rate_limited" -> "操作过于频繁，请稍后再试"
      "unauthorized" -> "登录状态已失效，请重新登录"
      else -> "服务器请求失败（HTTP $status）"
    }
    return SyncResult.Failure(message, code, isUnauthorized = code == "unauthorized")
  }

  private fun JsonElement?.stringValue(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.content

  @Serializable
  private data class LoginRequest(val username: String, val password: String)

  @Serializable
  private data class RegisterRequest(val username: String, val password: String, val inviteCode: String?)

  @Serializable
  private data class AuthResponse(
    val token: String,
    val userId: String? = null,
    val username: String? = null,
    val user: AuthUser? = null,
  )

  @Serializable
  private data class AuthUser(val id: String, val username: String)

  @Serializable
  private data class PushRequest(val cursor: Long, val changes: List<SyncTodoPayload>)
}

internal fun normalizeServerUrl(serverUrl: String): String = serverUrl.trim().trimEnd('/')
