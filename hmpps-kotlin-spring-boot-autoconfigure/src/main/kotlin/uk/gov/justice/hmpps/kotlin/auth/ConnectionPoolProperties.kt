package uk.gov.justice.hmpps.kotlin.auth

import org.apache.commons.logging.Log
import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.boot.SpringApplication
import org.springframework.boot.context.properties.bind.Bindable
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.logging.DeferredLogFactory
import org.springframework.core.Ordered
import org.springframework.core.env.ConfigurableEnvironment
import reactor.netty.resources.ConnectionProvider
import java.time.Duration

internal const val CONNECTION_POOL_PROPERTY_PREFIX = "hmpps.webclient.connection-pool"

/**
 * Settings for the connection pool shared by the HTTP clients created by this library.
 *
 * Idle connections can be silently closed by intermediaries (load balancers, ingress, NAT). Evicting them sooner stops
 * a closed connection being reused, which fails with "Connection reset by peer" / PrematureCloseException.
 *
 * [maxConnections] and [pendingAcquireMaxCount] fall back to the Reactor Netty defaults when not set.
 */
internal data class ConnectionPoolProperties(
  var enabled: Boolean = true,
  var maxIdleTime: Duration = Duration.ofSeconds(20),
  var maxLifeTime: Duration = Duration.ofMinutes(5),
  var evictInterval: Duration = Duration.ofSeconds(30),
  var pendingAcquireTimeout: Duration = Duration.ofSeconds(10),
  var maxConnections: Int? = null,
  var pendingAcquireMaxCount: Int? = null,
) {
  fun validate(): ConnectionPoolProperties {
    mapOf(
      "max-idle-time" to maxIdleTime,
      "max-life-time" to maxLifeTime,
      "evict-interval" to evictInterval,
      "pending-acquire-timeout" to pendingAcquireTimeout,
    ).forEach { (name, value) ->
      require(!value.isNegative && !value.isZero) { "$CONNECTION_POOL_PROPERTY_PREFIX.$name must be positive but was $value" }
    }
    mapOf("max-connections" to maxConnections, "pending-acquire-max-count" to pendingAcquireMaxCount).forEach { (name, value) ->
      require(value == null || value > 0) { "$CONNECTION_POOL_PROPERTY_PREFIX.$name must be positive but was $value" }
    }
    return this
  }

  fun toConnectionProvider(): ConnectionProvider = ConnectionProvider.builder("hmpps-webclient")
    .maxIdleTime(maxIdleTime)
    .maxLifeTime(maxLifeTime)
    .evictInBackground(evictInterval)
    .pendingAcquireTimeout(pendingAcquireTimeout)
    .apply { maxConnections?.let(::maxConnections) }
    .apply { pendingAcquireMaxCount?.let(::pendingAcquireMaxCount) }
    .build()
}

/**
 * The WebClient builder extensions are top-level functions with no access to the Spring context, so the settings are
 * held here. They are bound by [ConnectionPoolEnvironmentPostProcessor] before any beans are created.
 *
 * The pool is created once per JVM on first use, so settings bound after that (e.g. by a second Spring context in a test
 * suite) are ignored with a warning.
 */
internal object ConnectionPoolSettings {
  @Volatile
  private var settings = ConnectionPoolProperties()

  @Volatile
  private var poolCreated = false

  val current: ConnectionPoolProperties get() = settings

  val connectionProvider: ConnectionProvider? by lazy {
    poolCreated = true
    settings.takeIf { it.enabled }?.toConnectionProvider()
  }

  fun update(newSettings: ConnectionPoolProperties, log: Log) {
    if (poolCreated && newSettings != settings) {
      log.warn("HTTP client connection pool already created with $settings, ignoring $newSettings")
      return
    }
    settings = newSettings
  }
}

internal class ConnectionPoolEnvironmentPostProcessor(logFactory: DeferredLogFactory) :
  EnvironmentPostProcessor,
  Ordered {
  private val log = logFactory.getLog(ConnectionPoolEnvironmentPostProcessor::class.java)

  // Run after all other property sources (including application.yml) have been added
  override fun getOrder(): Int = Ordered.LOWEST_PRECEDENCE

  override fun postProcessEnvironment(environment: ConfigurableEnvironment, application: SpringApplication) {
    ConnectionPoolSettings.update(bindConnectionPoolProperties(environment), log)
  }
}

internal fun bindConnectionPoolProperties(environment: ConfigurableEnvironment): ConnectionPoolProperties {
  val properties = ConnectionPoolProperties()
  Binder.get(environment).bind(CONNECTION_POOL_PROPERTY_PREFIX, Bindable.ofInstance(properties))
  return properties.validate()
}
