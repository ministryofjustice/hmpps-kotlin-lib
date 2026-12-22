package uk.gov.justice.digital.hmpps.testapp.integration.wiremock

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.containing
import com.github.tomakehurst.wiremock.client.WireMock.exactly
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching
import com.github.tomakehurst.wiremock.http.HttpHeader
import com.github.tomakehurst.wiremock.http.HttpHeaders
import com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED
import org.junit.jupiter.api.extension.AfterAllCallback
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext
import java.time.LocalDateTime
import java.time.ZoneOffset

class HmppsAuthApiExtension :
  BeforeAllCallback,
  AfterAllCallback,
  BeforeEachCallback {
  companion object {
    @JvmField
    val hmppsAuth = HmppsAuthMockServer()
  }

  override fun beforeAll(context: ExtensionContext) {
    hmppsAuth.start()
    hmppsAuth.stubGrantToken()
  }

  override fun beforeEach(context: ExtensionContext) {
    // Reset stubs as well as requests so that stubs set by one test (e.g. health ping faults) don't leak into another.
    // The grant token stub is the only one tests rely on by default, so it is recreated here.
    hmppsAuth.resetAll()
    hmppsAuth.stubGrantToken()
  }

  override fun afterAll(context: ExtensionContext) {
    hmppsAuth.stop()
  }
}

class HmppsAuthMockServer : WireMockServer(WIREMOCK_PORT) {
  companion object {
    private const val WIREMOCK_PORT = 8090
  }

  fun stubGrantToken(delayMs: Int = 0) {
    stubFor(
      post(urlEqualTo("/auth/oauth/token"))
        .willReturn(
          aResponse()
            .withHeaders(HttpHeaders(HttpHeader("Content-Type", "application/json")))
            .withBody(
              """
                {
                  "token_type": "bearer",
                  "access_token": "ABCDE",
                  "expires_in": ${LocalDateTime.now().plusHours(1).toEpochSecond(ZoneOffset.UTC)}
                }
              """.trimIndent(),
            )
            .withFixedDelay(delayMs),
        ),
    )
  }

  fun stubHealthPing(status: Int) {
    stubFor(
      get("/auth/health/ping").willReturn(
        aResponse()
          .withHeader("Content-Type", "application/json")
          .withBody(if (status == 200) """{"status":"UP"}""" else """{"status":"DOWN"}""")
          .withStatus(status),
      ),
    )
  }

  fun stubHealthPingFailureThenOk(failure: ResponseDefinitionBuilder) {
    stubFor(
      get("/auth/health/ping").inScenario("ping").whenScenarioStateIs(STARTED)
        .willReturn(failure)
        .willSetStateTo("recovered"),
    )
    stubFor(
      get("/auth/health/ping").inScenario("ping").whenScenarioStateIs("recovered")
        .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""{"status":"UP"}""")),
    )
  }

  fun stubHealthPingFailure(failure: ResponseDefinitionBuilder) {
    stubFor(get("/auth/health/ping").willReturn(failure))
  }

  fun assertNumberHealthPingCalls(numberOfCalls: Int) {
    verify(exactly(numberOfCalls), getRequestedFor(urlEqualTo("/auth/health/ping")))
  }

  fun assertNumberStubGrantTokenCalls(numberOfCalls: Int) {
    verify(exactly(numberOfCalls), postRequestedFor(urlPathMatching("/auth/oauth/token")))
  }

  fun stubUsernameEnhancedGrantToken(username: String) {
    stubFor(
      post(urlEqualTo("/auth/oauth/token"))
        .withRequestBody(containing("grant_type=client_credentials"))
        .withRequestBody(containing("username=$username"))
        .willReturn(
          aResponse()
            .withHeaders(HttpHeaders(HttpHeader("Content-Type", "application/json")))
            .withBody(
              """
                {
                  "token_type": "bearer",
                  "access_token": "ABCDE"
                }
              """.trimIndent(),
            ),
        ),
    )
  }
}
