package com.openf1.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for RateLimitConfig WebFilter.
 *
 * The filter is tested without a Spring context — we construct it directly and set its
 * @Value fields via reflection, then exercise the filter logic through MockServerWebExchange.
 *
 * Strategy:
 *  - Non-/v1/ paths are always passed through without rate limiting.
 *  - /v1/ paths are rate-limited per IP.
 *  - Once the bucket is exhausted, 429 is returned with the Retry-After header.
 *  - X-Forwarded-For header is used when present; falls back to remote address.
 *  - Different IPs get independent buckets.
 */
class RateLimitConfigTest {

    private RateLimitConfig rateLimitConfig;
    private WebFilterChain passThrough;

    @BeforeEach
    void setUp() throws Exception {
        rateLimitConfig = new RateLimitConfig();

        // Inject @Value fields directly so we control the bucket capacity
        setField(rateLimitConfig, "requests", 3);
        setField(rateLimitConfig, "seconds", 10);

        // Simple pass-through chain that just completes
        passThrough = exchange -> Mono.empty();
    }

    // -------------------------------------------------------------------------
    // Non-/v1/ paths bypass rate limiting
    // -------------------------------------------------------------------------

    @Test
    void shouldPassThroughNonV1Path() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/swagger-ui.html").build());
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        StepVerifier.create(rateLimitConfig.filter(exchange, chain))
                .verifyComplete();

        verify(chain).filter(exchange);
    }

    @Test
    void shouldPassThroughApiDocsPath() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api-docs").build());
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        rateLimitConfig.filter(exchange, chain).block();

        verify(chain).filter(exchange);
    }

    @Test
    void shouldPassThroughActuatorPath() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/actuator/health").build());
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        rateLimitConfig.filter(exchange, chain).block();

        verify(chain).filter(exchange);
    }

    // -------------------------------------------------------------------------
    // /v1/ path — within limit
    // -------------------------------------------------------------------------

    @Test
    void shouldAllowRequestWhenWithinRateLimit() {
        MockServerWebExchange exchange = exchangeWithIp("/v1/laps", "10.0.0.1");
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // First request — well within the limit of 3
        rateLimitConfig.filter(exchange, chain).block();

        verify(chain).filter(exchange);
        assertThat(exchange.getResponse().getStatusCode()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void shouldAllowUpToConfiguredLimitRequestsForSameIp() {
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // 3 requests allowed (limit = 3)
        for (int i = 0; i < 3; i++) {
            MockServerWebExchange exchange = exchangeWithIp("/v1/laps", "10.0.0.2");
            rateLimitConfig.filter(exchange, chain).block();
            assertThat(exchange.getResponse().getStatusCode())
                    .as("Request %d should be allowed", i + 1)
                    .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        }
    }

    // -------------------------------------------------------------------------
    // /v1/ path — limit exceeded
    // -------------------------------------------------------------------------

    @Test
    void shouldReturn429WhenRateLimitExceeded() {
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // Exhaust the bucket (limit = 3)
        for (int i = 0; i < 3; i++) {
            MockServerWebExchange exchange = exchangeWithIp("/v1/sessions", "10.0.0.3");
            rateLimitConfig.filter(exchange, chain).block();
        }

        // 4th request should be rejected
        MockServerWebExchange fourthExchange = exchangeWithIp("/v1/sessions", "10.0.0.3");
        rateLimitConfig.filter(fourthExchange, chain).block();

        assertThat(fourthExchange.getResponse().getStatusCode())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void shouldAddRetryAfterHeaderWhenRateLimitExceeded() throws Exception {
        setField(rateLimitConfig, "requests", 1);
        setField(rateLimitConfig, "seconds", 60);

        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // Exhaust the single-token bucket
        rateLimitConfig.filter(exchangeWithIp("/v1/laps", "10.0.0.4"), chain).block();

        // Next request should have the header
        MockServerWebExchange rejected = exchangeWithIp("/v1/laps", "10.0.0.4");
        rateLimitConfig.filter(rejected, chain).block();

        String retryAfter = rejected.getResponse().getHeaders()
                .getFirst("X-Rate-Limit-Retry-After-Seconds");
        assertThat(retryAfter).isEqualTo("60");
    }

    @Test
    void shouldNotInvokeFilterChainWhenRateLimitExceeded() {
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // Exhaust the bucket
        for (int i = 0; i < 3; i++) {
            rateLimitConfig.filter(exchangeWithIp("/v1/laps", "10.0.0.5"), chain).block();
        }

        // 4th call — chain.filter should not be invoked
        MockServerWebExchange rejected = exchangeWithIp("/v1/laps", "10.0.0.5");
        rateLimitConfig.filter(rejected, chain).block();

        // chain.filter was called exactly 3 times (allowed ones), not 4
        verify(chain, times(3)).filter(any());
    }

    // -------------------------------------------------------------------------
    // IP resolution
    // -------------------------------------------------------------------------

    @Test
    void shouldUseDifferentBucketsForDifferentIps() {
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // Exhaust bucket for IP A (3 requests)
        for (int i = 0; i < 3; i++) {
            rateLimitConfig.filter(exchangeWithIp("/v1/laps", "10.0.0.10"), chain).block();
        }

        // IP B should still have its own fresh bucket
        MockServerWebExchange exchangeB = exchangeWithIp("/v1/laps", "10.0.0.11");
        rateLimitConfig.filter(exchangeB, chain).block();

        assertThat(exchangeB.getResponse().getStatusCode())
                .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void shouldExtractIpFromXForwardedForHeader() throws Exception {
        setField(rateLimitConfig, "requests", 1);
        setField(rateLimitConfig, "seconds", 10);

        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // First request from forwarded IP — uses the bucket
        MockServerWebExchange first = exchangeWithForwardedFor("/v1/laps", "203.0.113.1", "10.0.0.20");
        rateLimitConfig.filter(first, chain).block();

        // Second request from same forwarded IP — should be rate limited
        MockServerWebExchange second = exchangeWithForwardedFor("/v1/laps", "203.0.113.1", "10.0.0.20");
        rateLimitConfig.filter(second, chain).block();

        assertThat(second.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void shouldUseFirstIpFromXForwardedForWhenMultiplePresent() throws Exception {
        setField(rateLimitConfig, "requests", 1);
        setField(rateLimitConfig, "seconds", 10);

        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // X-Forwarded-For: client, proxy1, proxy2
        MockServerWebExchange first = exchangeWithForwardedFor(
                "/v1/laps", "203.0.113.5, 10.1.1.1, 10.2.2.2", "10.0.0.30");
        rateLimitConfig.filter(first, chain).block();

        // Same first IP in chain → same bucket → rate limited
        MockServerWebExchange second = exchangeWithForwardedFor(
                "/v1/laps", "203.0.113.5, 10.3.3.3", "10.0.0.30");
        rateLimitConfig.filter(second, chain).block();

        assertThat(second.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private MockServerWebExchange exchangeWithIp(String path, String ip) {
        return MockServerWebExchange.from(
                MockServerHttpRequest.get(path)
                        .remoteAddress(new InetSocketAddress(ip, 12345))
                        .build());
    }

    private MockServerWebExchange exchangeWithForwardedFor(String path, String forwardedFor, String remoteIp) {
        return MockServerWebExchange.from(
                MockServerHttpRequest.get(path)
                        .header("X-Forwarded-For", forwardedFor)
                        .remoteAddress(new InetSocketAddress(remoteIp, 12345))
                        .build());
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
