package uk.gov.justice.hmpps.kotlin.auth

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.boot.logging.DeferredLogFactory
import org.springframework.core.env.SystemEnvironmentPropertySource
import org.springframework.core.io.support.SpringFactoriesLoader
import org.springframework.mock.env.MockEnvironment
import java.time.Duration

class ConnectionPoolPropertiesTest {

  @Test
  fun `should bind settings from properties and environment variables`() {
    val environment = MockEnvironment()
      .withProperty("hmpps.webclient.connection-pool.max-idle-time", "10s")
      .withProperty("hmpps.webclient.connection-pool.max-connections", "100")
    environment.propertySources.addLast(
      SystemEnvironmentPropertySource("systemEnvironment", mapOf("HMPPS_WEBCLIENT_CONNECTION_POOL_PENDING_ACQUIRE_TIMEOUT" to "3s")),
    )

    val properties = bindConnectionPoolProperties(environment)

    assertThat(properties).isEqualTo(
      ConnectionPoolProperties(maxIdleTime = Duration.ofSeconds(10), maxConnections = 100, pendingAcquireTimeout = Duration.ofSeconds(3)),
    )
  }

  @Test
  fun `should reject non positive durations`() {
    val environment = MockEnvironment().withProperty("hmpps.webclient.connection-pool.max-idle-time", "0s")

    assertThatThrownBy { bindConnectionPoolProperties(environment) }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessageContaining("max-idle-time")
  }

  @Test
  fun `should reject non positive max connections`() {
    val environment = MockEnvironment().withProperty("hmpps.webclient.connection-pool.max-connections", "0")

    assertThatThrownBy { bindConnectionPoolProperties(environment) }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessageContaining("max-connections")
  }

  @Test
  fun `should be registered as an environment post processor`() {
    val postProcessors = SpringFactoriesLoader.forDefaultResourceLocation().load(
      EnvironmentPostProcessor::class.java,
      SpringFactoriesLoader.ArgumentResolver.of(DeferredLogFactory::class.java, DeferredLogFactory { it.get() }),
    )

    assertThat(postProcessors).hasAtLeastOneElementOfType(ConnectionPoolEnvironmentPostProcessor::class.java)
  }
}
