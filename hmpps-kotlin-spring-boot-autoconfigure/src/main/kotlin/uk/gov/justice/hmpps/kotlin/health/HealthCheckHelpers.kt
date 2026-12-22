package uk.gov.justice.hmpps.kotlin.health

import org.springframework.boot.health.contributor.Health
import org.springframework.boot.health.contributor.HealthIndicator
import org.springframework.boot.health.contributor.ReactiveHealthIndicator
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientRequestException
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.core.publisher.Mono
import reactor.util.retry.Retry

abstract class HealthPingCheck(private val webClient: WebClient) : HealthIndicator {
  override fun health(): Health = webClient.ping()
    .block() ?: Health.down().withDetail("HttpStatus", "No response returned from ping").build()
}
abstract class ReactiveHealthPingCheck(private val webClient: WebClient) : ReactiveHealthIndicator {
  override fun health(): Mono<Health> = webClient.ping()
}

// A small proportion of pings fail with a read timeout or connection reset for transient network reasons. Retry once
// so that a single blip doesn't take the whole health endpoint down, which is likely when there are many dependencies.
private fun WebClient.ping(): Mono<Health> = get()
  .uri("/health/ping")
  .retrieve()
  .toEntity(String::class.java)
  .retryWhen(
    Retry.max(1)
      .filter { it is WebClientRequestException }
      .onRetryExhaustedThrow { _, signal -> signal.failure() },
  )
  .flatMap { Mono.just(Health.up().withDetail("HttpStatus", it.statusCode).build()) }
  .onErrorResume(WebClientResponseException::class.java) {
    Mono.just(
      Health.down(it).withDetail("body", it.responseBodyAsString).withDetail("HttpStatus", it.statusCode).build(),
    )
  }
  .onErrorResume(Exception::class.java) { Mono.just(Health.down(it).build()) }
