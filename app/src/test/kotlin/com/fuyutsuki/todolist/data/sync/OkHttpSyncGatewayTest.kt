package com.fuyutsuki.todolist.data.sync

import com.fuyutsuki.todolist.domain.sync.ServerHealth
import com.fuyutsuki.todolist.domain.sync.SyncPullResponse
import com.fuyutsuki.todolist.domain.sync.SyncResult
import com.fuyutsuki.todolist.domain.sync.SyncSession
import com.fuyutsuki.todolist.domain.sync.SyncTodoPayload
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class OkHttpSyncGatewayTest {
  @get:Rule
  val server = MockWebServer()

  private val gateway = OkHttpSyncGateway()
  private val baseUrl: String get() = server.url("/").toString().trimEnd('/')

  @Test
  fun healthUsesGetAndReadsRegistrationFlagsIgnoringAdditionalFields() = runBlocking {
    enqueue(200, """{"allowRegistration":true,"inviteRequired":false,"extra":"ignored"}""")

    assertEquals(SyncResult.Success(ServerHealth(true, false)), gateway.checkHealth(" $baseUrl/// "))

    val request = takeRequest("GET", "/api/v1/health")
    assertNull(request.getHeader("Authorization"))
    assertEquals(0L, request.bodySize)
  }

  @Test
  fun registerSendsInviteAndMapsFlatSessionResponse() = runBlocking {
    enqueue(201, """{"token":"test-token","userId":"user-1","username":"tester","extra":true}""")

    assertEquals(
      SyncResult.Success(SyncSession(baseUrl, "test-token", "user-1", "tester")),
      gateway.register("$baseUrl/", "tester", "test-password", "test-invite"),
    )
    val request = takeRequest("POST", "/api/v1/auth/register")
    assertNull(request.getHeader("Authorization"))
    assertJson(
      """{"username":"tester","password":"test-password","inviteCode":"test-invite"}""",
      request,
    )
  }

  @Test
  fun registerEncodesNullInviteCode() = runBlocking {
    enqueue(201, """{"token":"test-token","userId":"user-1","username":"tester"}""")

    gateway.register(baseUrl, "tester", "test-password", null)

    assertJson(
      """{"username":"tester","password":"test-password","inviteCode":null}""",
      takeRequest("POST", "/api/v1/auth/register"),
    )
  }

  @Test
  fun loginUsesApiV1AndMapsNestedUser() = runBlocking {
    enqueue(200, """{"token":"test-token","user":{"id":"user-1","username":"tester"}}""")

    assertEquals(
      SyncResult.Success(SyncSession(baseUrl, "test-token", "user-1", "tester")),
      gateway.login(baseUrl, "tester", "test-password"),
    )
    assertJson(
      """{"username":"tester","password":"test-password"}""",
      takeRequest("POST", "/api/v1/auth/login"),
    )
  }

  @Test
  fun syncUsesBearerAndSerializesNullableFieldsWhileReadingDeltaResponse() = runBlocking {
    val tombstone = SyncTodoPayload(
      syncId = "local-1",
      content = "Deleted locally",
      createdDate = "2026-04-30",
      isPinned = false,
      createdAt = 10L,
      updatedAt = 20L,
      deletedAt = 20L,
    )
    enqueue(
      200,
      """
      {"cursor":9,"serverTime":30,"changes":[{
        "syncId":"remote-1","content":"Pulled","createdDate":"2026-04-30","isPinned":true,
        "pinnedAt":24,"completedDate":null,"completedAt":null,"createdAt":21,"updatedAt":25,
        "deletedAt":null,"extra":"ignored"
      }]}
      """.trimIndent(),
    )

    val result = gateway.sync(baseUrl, "test-token", 7L, listOf(tombstone))

    val request = takeRequest("POST", "/api/v1/sync")
    assertEquals("Bearer test-token", request.getHeader("Authorization"))
    assertJson(
      """
      {"cursor":7,"changes":[{
        "syncId":"local-1","content":"Deleted locally","createdDate":"2026-04-30","isPinned":false,
        "pinnedAt":null,"completedDate":null,"completedAt":null,"createdAt":10,"updatedAt":20,"deletedAt":20
      }]}
      """.trimIndent(),
      request,
    )
    assertEquals(
      SyncResult.Success(
        SyncPullResponse(
          9L,
          30L,
          listOf(
            SyncTodoPayload(
              syncId = "remote-1",
              content = "Pulled",
              createdDate = "2026-04-30",
              isPinned = true,
              pinnedAt = 24L,
              createdAt = 21L,
              updatedAt = 25L,
            ),
          ),
        ),
      ),
      result,
    )
  }

  @Test
  fun logoutSendsBearerAndAcceptsEmptyResponse() = runBlocking {
    enqueue(204, "")

    assertEquals(SyncResult.Success(Unit), gateway.logout(baseUrl, "test-token"))

    val request = takeRequest("POST", "/api/v1/auth/logout")
    assertEquals("Bearer test-token", request.getHeader("Authorization"))
    assertEquals(0L, request.bodySize)
  }

  @Test
  fun mapsRegistrationErrorsToLocalizedFailures() = runBlocking {
    enqueue(400, """{"error":{"code":"invalid_invite_code","message":"Invalid code"}}""")
    enqueue(403, """{"code":"registration_disabled","message":"Disabled"}""")
    enqueue(409, """{"code":"username_taken"}""")

    assertEquals(
      SyncResult.Failure("邀请码不正确", "invalid_invite_code"),
      gateway.register(baseUrl, "tester", "test-password", "incorrect"),
    )
    assertEquals(
      SyncResult.Failure("服务端已关闭注册", "registration_disabled"),
      gateway.register(baseUrl, "tester", "test-password", null),
    )
    assertEquals(
      SyncResult.Failure("该用户名已被占用", "username_taken"),
      gateway.register(baseUrl, "tester", "test-password", null),
    )
  }

  @Test
  fun mapsRateLimitAndDistinguishesInvalidCredentialsFromExpiredSession() = runBlocking {
    enqueue(429, """{"error":"rate_limited"}""")
    enqueue(401, """{"code":"invalid_credentials"}""")
    enqueue(401, """{"code":"unauthorized"}""")
    enqueue(401, "")

    assertEquals(
      SyncResult.Failure("操作过于频繁，请稍后再试", "rate_limited"),
      gateway.login(baseUrl, "tester", "test-password"),
    )
    assertEquals(
      SyncResult.Failure("用户名或密码错误", "invalid_credentials"),
      gateway.login(baseUrl, "tester", "test-password"),
    )
    repeat(2) {
      assertEquals(
        SyncResult.Failure("登录状态已失效，请重新登录", "unauthorized", isUnauthorized = true),
        gateway.sync(baseUrl, "expired-token", 0L, emptyList()),
      )
    }
  }

  @Test
  fun missingSchemeIsRejectedBeforeSendingARequest() = runBlocking {
    assertEquals(
      SyncResult.Failure("服务器地址需以 http:// 或 https:// 开头"),
      gateway.checkHealth(baseUrl.substringAfter("://")),
    )
    assertEquals(0, server.requestCount)
  }

  private fun enqueue(status: Int, body: String) {
    server.enqueue(MockResponse().setResponseCode(status).setBody(body))
  }

  private fun takeRequest(method: String, path: String): RecordedRequest {
    val request = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
    assertEquals(method, request.method)
    assertEquals(path, request.path)
    return request
  }

  private fun assertJson(expected: String, request: RecordedRequest) {
    assertEquals("application/json; charset=utf-8", request.getHeader("Content-Type"))
    assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(request.body.readUtf8()))
  }
}
