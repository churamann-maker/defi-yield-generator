package com.portfolio.yieldoptimizer.config;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Configuration for WebClient used to call external APIs.
 *
 * We use WebClient (reactive) instead of RestTemplate because:
 * 1. RestTemplate is being deprecated in favor of WebClient
 * 2. WebClient supports both sync and async operations
 * 3. Better timeout and error handling
 * 4. More efficient for multiple concurrent API calls
 *
 * This client is used for:
 * - The Graph API (subgraph queries)
 * - Direct RPC calls to blockchain nodes
 * - Price feed APIs
 */
@Configuration
public class WebClientConfig {

    private static final Logger log = LoggerFactory.getLogger(WebClientConfig.class);

    /**
     * Connection timeout for HTTP connections.
     * If the server doesn't accept connection within this time, fail.
     */
    private static final int CONNECT_TIMEOUT_MS = 10_000;

    /**
     * Read timeout - how long to wait for response data.
     * Subgraph queries can be slow during high load.
     */
    private static final int READ_TIMEOUT_SECONDS = 30;

    /**
     * Write timeout - how long to wait when sending request.
     */
    private static final int WRITE_TIMEOUT_SECONDS = 10;

    /**
     * Maximum buffer size for response bodies.
     * Subgraph responses can be large with lots of data.
     */
    private static final int MAX_BUFFER_SIZE = 16 * 1024 * 1024; // 16 MB

    /**
     * Creates the main WebClient bean for The Graph API calls.
     *
     * @return Configured WebClient instance
     */
    @Bean
    public WebClient webClient() {
        // Configure Netty HTTP client with timeouts
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT_MS)
                .responseTimeout(Duration.ofSeconds(READ_TIMEOUT_SECONDS))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)));

        // Increase buffer size for large responses
        ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(configurer -> configurer
                        .defaultCodecs()
                        .maxInMemorySize(MAX_BUFFER_SIZE))
                .build();

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .exchangeStrategies(strategies)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                // Add request logging filter
                .filter(logRequest())
                // Add response logging filter
                .filter(logResponse())
                .build();
    }

    /**
     * WebClient specifically configured for The Graph subgraph queries.
     * Includes the base URL for The Graph's hosted service.
     *
     * @return WebClient for Graph API
     */
    @Bean(name = "graphWebClient")
    public WebClient graphWebClient() {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT_MS)
                .responseTimeout(Duration.ofSeconds(READ_TIMEOUT_SECONDS));

        ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(configurer -> configurer
                        .defaultCodecs()
                        .maxInMemorySize(MAX_BUFFER_SIZE))
                .build();

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .exchangeStrategies(strategies)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .filter(logRequest())
                .filter(logResponse())
                .build();
    }

    /**
     * Filter to log outgoing requests.
     * Useful for debugging API integration issues.
     */
    private ExchangeFilterFunction logRequest() {
        return ExchangeFilterFunction.ofRequestProcessor(request -> {
            log.debug("Request: {} {}", request.method(), request.url());
            return Mono.just(request);
        });
    }

    /**
     * Filter to log response status.
     * Helps identify API failures quickly.
     */
    private ExchangeFilterFunction logResponse() {
        return ExchangeFilterFunction.ofResponseProcessor(response -> {
            log.debug("Response status: {}", response.statusCode());
            return Mono.just(response);
        });
    }
}
