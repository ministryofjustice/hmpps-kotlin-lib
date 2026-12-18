# Web Client Configuration

## What is provided?

For servlet based web servers:

* an `OAuth2AuthorizedClientManager` bean is created. This client manager will be configured to use the `GlobalPrincipalOAuth2AuthorizedClientService` 
as the `OAuth2AuthorizedClientService` which caches client credentials tokens under a "global" principal name ("global-system-principal") instead of 
the name of the authenticate principal in the Spring `SecurityContextHolder`. This is to avoid unnecessary token requests to HMPPS Auth.
* an extension function to `WebClient.Builder` called `authorisedWebClient` for creating `WebClient`s that are authorized with an OAuth2 token
* an extension function to `WebClient.Builder` called `healthWebClient` for creating `WebClient`s that are unauthorized and are used to call `/health` endpoints
* a default timeout of 30 seconds when fetching client credentials 
* a method for constructing a "usernameAware" `OAuth2AuthorizedClientManager`. The `OAuth2AuthorizedClientManager` can be added to a request scoped
`WebClient` and will add the username of the authenticated principal as a parameter in the client credentials token request. This is
used to embed the username in context within the token so it can be passed to downstream services.
* outbound API calls and OAuth2 client credentials token acquisition honour `HTTP_PROXY` / `HTTPS_PROXY` / `NO_PROXY` environment variables and the equivalent Java proxy system properties (case insensitive)

For an example of how to create `WebClient` instances see class `WebClientConfiguration` in subproject `test-app`.

> **NOTE** If your application requires client credentials tokens to be cached per principal e.g. if the principal name is being injected into the token request
> then the default `OAuth2AuthorizedClientManager` will not be appropriate and should be overridden.

For reactive based web servers:
* a `ReactiveOAuth2AuthorizedClientManager` bean is created. This client manager will be configured to use the `ReactiveGlobalPrincipalOAuth2AuthorizedClientService`
as the `ReactiveOAuth2AuthorizedClientService` which caches client credentials tokens under a "global" principal name ("global-system-principal") instead of
the name of the authenticate principal in the Spring `ReactiveSecurityContextHolder`. This is to avoid unnecessary token requests to HMPPS Auth.
* an extension function to `WebClient.Builder` called `reactiveAuthorisedWebClient` for creating `WebClient`s that are authorized with an OAuth2 token
* an extension function to `WebClient.Builder` called `reactiveHealthWebClient` for creating `WebClient`s that are unauthorized and are used to call /health endpoints
* a default timeout of 30 seconds when fetching client credentials
* a method for constructing a "usernameAware" `ReactiveOAuth2AuthorizedClientManager`. The `ReactiveOAuth2AuthorizedClientManager` utilises an
exchange filter function to dynamically add the username of the authenticated principal as a parameter in the client credentials token request. This is 
used to embed the username in context within the token so it can be passed to downstream services.
* outbound API calls and OAuth2 client credentials token acquisition honour `HTTP_PROXY` / `HTTPS_PROXY` / `NO_PROXY` environment variables and the equivalent Java proxy system properties (case insensitive)

For an example of how to create `WebClient` instances see class `WebClientConfiguration` in subproject `test-app-reactive`

> **NOTE** If your application requires client credentials tokens to be cached per principal e.g. if the principal name is being injected into the token request
> then the default `ReactiveOAuth2AuthorizedClientManager` will not be appropriate and should be overridden.

## What can I customize?

It is possible to customize the default timeouts for the `WebClient` instances created. This would be done in the `@Bean` definition when creating web clients. For examples see class `WebClientConfiguration` in either `test-app` or `test-app-reavtive`.

You can change the default 30 second timeout when fetching client credentials. To do this provide your own `OAuth2AuthorizedClientProvider` / `ReactiveOAuth2AuthorizedClientProvider` bean using either the `WebClient.Builder.reactiveOAuth2AuthorizedClientProvider` or `oAuth2AuthorizedClientProvider` functions provided by the library. See examples in `WebClientCustomizerTest.CustomizerConfiguration` in `test-app` and `test-app-reactive`.

For additional customizations you would need to opt out entirely.

### Connection pool

HTTP clients created by the library (`WebClient`s and the client credentials token clients) share a Reactor Netty connection pool. It closes idle connections before intermediaries such as load balancers, ingress or NAT do. Without this, a pooled connection that has been closed silently by the other side can be reused, and the request fails with `Connection reset by peer` or `PrematureCloseException`.

The defaults can be overridden with standard Spring properties, either in `application.yml` or as environment variables such as `HMPPS_WEBCLIENT_CONNECTION_POOL_MAX_IDLE_TIME=10s`. Durations accept values like `20s` or `5m`.

| Property | Default | Description |
|---|---|---|
| `hmpps.webclient.connection-pool.max-idle-time` | `20s` | Close connections idle for longer than this. Keep it below the shortest idle timeout of any intermediary between you and the services you call. |
| `hmpps.webclient.connection-pool.max-life-time` | `5m` | Maximum age of a connection, regardless of use. |
| `hmpps.webclient.connection-pool.evict-interval` | `30s` | How often the pool is swept in the background for expired connections. Expired connections are never handed out, even before they are swept. |
| `hmpps.webclient.connection-pool.pending-acquire-timeout` | `10s` | How long a request waits for a free connection when the pool is full. This wait is not covered by the connection or response timeouts. Reactor Netty's default is 45s. |
| `hmpps.webclient.connection-pool.max-connections` | Reactor Netty default | Maximum connections per remote host. The Reactor Netty default is `max(2 x CPUs, 16)`. |
| `hmpps.webclient.connection-pool.pending-acquire-max-count` | Reactor Netty default | Maximum requests waiting for a connection per remote host. The Reactor Netty default is `2 x max-connections`. |
| `hmpps.webclient.connection-pool.enabled` | `true` | Set to `false` to revert to Reactor Netty's default global pool. All the settings above are then ignored. |

Notes:
* The properties are bound by an `EnvironmentPostProcessor` at startup. Invalid values (non-positive durations or counts) fail startup.
* Settings with a library default take precedence over the equivalent `reactor.netty.pool.*` system properties. Settings left as the Reactor Netty default still honour them.
* There is one pool per JVM, created on first use. If several Spring contexts start in the same JVM (e.g. in a test suite), the first settings used apply, and different settings from later contexts are logged and ignored.
* `WebClient`s that you build yourself without the library's builder functions, or whose connector you replace with `mutate().clientConnector(...)`, do not use this pool.

## How do I opt out?

The `OAuth2AuthorizedClientManager`/`ReactiveOAuth2AuthorizedClientManager` beans have annotation `@ConditionalOnMissingBean` so you can override them with your own implementation.

Though we recommend using the `WebClient.Builder` extension functions to create `WebClient` instances, you can still inject a `WebClient.Builder` into `@Configuration` to create your own customized `WebClient`s.

## Real World Examples

Search Github for real world examples:

[Servlet](https://github.com/search?q=org%3Aministryofjustice+uk.gov.justice.hmpps.kotlin.auth.authorisedWebClient&type=code)

[Reactive](https://github.com/search?q=org%3Aministryofjustice+uk.gov.justice.hmpps.kotlin.auth.reactiveAuthorisedWebClient&type=code)
