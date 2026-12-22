package uk.gov.justice.digital.hmpps.testapp.integration.health

import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.testapp.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.testapp.integration.wiremock.HmppsAuthApiExtension.Companion.hmppsAuth

class HealthPingCheckTest : IntegrationTestBase() {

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

  @Test
  fun `Health page retries a ping after a connection error`() {
    stubPingWithResponse(200)
    hmppsAuth.stubHealthPingFaultThenOk()

    webTestClient.get()
      .uri("/health")
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("components.hmppsAuth.status").isEqualTo("UP")

    hmppsAuth.assertNumberHealthPingCalls(2)
  }

  @Test
  fun `Health page reports down if ping retry also fails`() {
    stubPingWithResponse(200)
    hmppsAuth.stubHealthPingFault()

    webTestClient.get()
      .uri("/health")
      .exchange()
      .expectStatus()
      .is5xxServerError
      .expectBody()
      .jsonPath("components.hmppsAuth.status").isEqualTo("DOWN")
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
