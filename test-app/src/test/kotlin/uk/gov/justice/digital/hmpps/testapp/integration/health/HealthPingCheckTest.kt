package uk.gov.justice.digital.hmpps.testapp.integration.health

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.http.Fault
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Named.named
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.web.reactive.function.client.WebClientRequestException
import uk.gov.justice.digital.hmpps.testapp.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.testapp.integration.wiremock.HmppsAuthApiExtension.Companion.hmppsAuth

class HealthPingCheckTest : IntegrationTestBase() {
  companion object {
    // The health timeout is 1s in application-test.yml
    @JvmStatic
    fun connectionErrors(): List<Named<ResponseDefinitionBuilder>> = listOf(
      named("connection reset", aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)),
      named("read timeout", aResponse().withFixedDelay(1500)),
    )
  }

  @Test
  fun `Health page reports ok`() {
    stubPingWithResponse(200)

    webTestClient.get()
      .uri("/health")
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("status").isEqualTo("UP")
  }

  @Test
  fun `Health page reports down`() {
    stubPingWithResponse(503)

    webTestClient.get()
      .uri("/health")
      .exchange()
      .expectStatus()
      .is5xxServerError
      .expectBody()
      .jsonPath("status").isEqualTo("DOWN")
      .jsonPath("components.hmppsAuth.status").isEqualTo("DOWN")
      .jsonPath("components.prisonApi.status").isEqualTo("DOWN")
  }

  @ParameterizedTest
  @MethodSource("connectionErrors")
  fun `Health page retries a ping after a connection error`(failure: ResponseDefinitionBuilder) {
    stubPingWithResponse(200)
    hmppsAuth.stubHealthPingFailureThenOk(failure)

    webTestClient.get()
      .uri("/health")
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("components.hmppsAuth.status").isEqualTo("UP")

    hmppsAuth.assertNumberHealthPingCalls(2)
  }

  @ParameterizedTest
  @MethodSource("connectionErrors")
  fun `Health page reports down with the connection error if ping retry also fails`(failure: ResponseDefinitionBuilder) {
    stubPingWithResponse(200)
    hmppsAuth.stubHealthPingFailure(failure)

    webTestClient.get()
      .uri("/health")
      .exchange()
      .expectStatus()
      .is5xxServerError
      .expectBody()
      .jsonPath("components.hmppsAuth.status").isEqualTo("DOWN")
      .jsonPath("components.hmppsAuth.details.error").value<String> {
        assertThat(it).startsWith(WebClientRequestException::class.java.name)
      }
      .jsonPath("components.prisonApi.status").isEqualTo("UP")

    hmppsAuth.assertNumberHealthPingCalls(2)
  }

  @Test
  fun `Health page does not retry an error response`() {
    stubPingWithResponse(503)

    webTestClient.get()
      .uri("/health")
      .exchange()
      .expectStatus()
      .is5xxServerError

    hmppsAuth.assertNumberHealthPingCalls(1)
  }

  @Test
  fun `Health ping page is accessible`() {
    webTestClient.get()
      .uri("/health/ping")
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("status").isEqualTo("UP")
  }

  @Test
  fun `readiness reports ok`() {
    webTestClient.get()
      .uri("/health/readiness")
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("status").isEqualTo("UP")
  }

  @Test
  fun `liveness reports ok`() {
    webTestClient.get()
      .uri("/health/liveness")
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("status").isEqualTo("UP")
  }
}
