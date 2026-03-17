package com.openf1.service;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.openf1.config.CacheConfig;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Tests for ProxyService.
 *
 * Two test setups are used:
 *  1. MockWebServer + real CacheManager — for full-stack flow tests (upstream fetch, caching).
 *  2. MockitoExtension with mocked CacheManager / LatestKeyService — for cache hit/miss
 *     and "latest" key resolution branch logic.
 *
 * Strategy:
 *  - Happy path: proxies to upstream and returns the parsed list.
 *  - Cache hit: second call does not re-fetch from upstream.
 *  - Cache miss: first call always hits upstream.
 *  - "latest" session_key: calls LatestKeyService.resolveLatestSessionKey() and substitutes.
 *  - "latest" meeting_key: calls LatestKeyService.resolveLatestMeetingKey() and substitutes.
 *  - Both "latest": both resolutions run concurrently.
 *  - csv param is stripped before forwarding to upstream.
 *  - Upstream 5xx propagates as a reactor error.
 *  - Null CacheManager cache — gracefully bypasses caching.
 */
@ExtendWith(MockitoExtension.class)
class ProxyServiceTest {

    // ---- Setup shared across tests that need MockWebServer ----

    private MockWebServer mockServer;
    private WebClient webClient;

    // ---- Mocks for unit-level tests ----
    @Mock
    private LatestKeyService latestKeyService;
    @Mock
    private CacheManager mockCacheManager;
    @Mock
    private Cache mockCache;
    @Mock
    private Cache.ValueWrapper mockValueWrapper;

    private CacheManager realCacheManager;

    @BeforeEach
    void setUp() throws IOException {
        mockServer = new MockWebServer();
        mockServer.start();

        webClient = WebClient.builder()
                .baseUrl(mockServer.url("/").toString())
                .build();

        // A real Caffeine cache manager with a generous TTL for tests
        CaffeineCacheManager caffeineCacheManager = new CaffeineCacheManager(CacheConfig.PROXY_CACHE);
        caffeineCacheManager.setCaffeine(
                Caffeine.newBuilder().expireAfterWrite(30, TimeUnit.SECONDS).maximumSize(500)
        );
        realCacheManager = caffeineCacheManager;
    }

    @AfterEach
    void tearDown() throws IOException {
        mockServer.shutdown();
    }

    // -------------------------------------------------------------------------
    // Happy path — upstream fetch with real cache (first call = cache miss)
    // -------------------------------------------------------------------------

    @Test
    void shouldFetchFromUpstreamAndReturnParsedListOnCacheMiss() {
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"driver_number\":44,\"speed\":320},"
                        + "{\"driver_number\":1,\"speed\":315}]")
                .addHeader("Content-Type", "application/json"));

        // Use a fresh LatestKeyService backed by the same mock server
        // (no "latest" params, so it will never be called)
        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("session_key", "9158");

        StepVerifier.create(proxyService.proxy("car_data", params))
                .assertNext(list -> {
                    assertThat(list).hasSize(2);
                    assertThat(list.get(0)).containsEntry("driver_number", 44);
                    assertThat(list.get(1)).containsEntry("driver_number", 1);
                })
                .verifyComplete();
    }

    @Test
    void shouldStripCsvParamBeforeForwardingToUpstream() throws InterruptedException {
        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));

        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("session_key", "9158");
        params.add("csv", "true");

        proxyService.proxy("laps", params).block();

        RecordedRequest request = mockServer.takeRequest();
        assertThat(request.getPath()).doesNotContain("csv");
        assertThat(request.getPath()).contains("session_key=9158");
    }

    @Test
    void shouldReturnEmptyListWhenUpstreamReturnsEmptyArray() {
        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));

        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        StepVerifier.create(proxyService.proxy("laps", new LinkedMultiValueMap<>()))
                .assertNext(list -> assertThat(list).isEmpty())
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Cache hit — second call must NOT reach the upstream
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnCachedResultOnSecondCallWithSameParams() throws InterruptedException {
        // First response
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"lap_number\":1}]")
                .addHeader("Content-Type", "application/json"));

        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("session_key", "9158");

        // First call — populates cache
        proxyService.proxy("laps", params).block();
        // Second call — should hit cache, NOT enqueue another response
        List<Map<String, Object>> secondResult = proxyService.proxy("laps", params).block();

        // Only one request should have been made to upstream
        assertThat(mockServer.getRequestCount()).isEqualTo(1);
        assertThat(secondResult).hasSize(1);
    }

    @Test
    void shouldFetchUpstreamAgainWhenParamsDiffer() {
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"lap_number\":1}]")
                .addHeader("Content-Type", "application/json"));
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"lap_number\":2}]")
                .addHeader("Content-Type", "application/json"));

        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        MultiValueMap<String, String> params1 = new LinkedMultiValueMap<>();
        params1.add("session_key", "9158");

        MultiValueMap<String, String> params2 = new LinkedMultiValueMap<>();
        params2.add("session_key", "9159");

        proxyService.proxy("laps", params1).block();
        proxyService.proxy("laps", params2).block();

        assertThat(mockServer.getRequestCount()).isEqualTo(2);
    }

    // -------------------------------------------------------------------------
    // "latest" key resolution — session_key
    // -------------------------------------------------------------------------

    @Test
    void shouldResolveLatestSessionKeyAndSubstituteItIntoParams() throws InterruptedException {
        // LatestKeyService will fetch /sessions → we enqueue that first
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":9158,\"meeting_key\":1210}]")
                .addHeader("Content-Type", "application/json"));
        // Then the actual proxy fetch
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"driver_number\":44}]")
                .addHeader("Content-Type", "application/json"));

        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("session_key", "latest");

        proxyService.proxy("drivers", params).block();

        // The second request (to "drivers") should contain the resolved numeric key
        mockServer.takeRequest(); // skip the /sessions call
        RecordedRequest driversRequest = mockServer.takeRequest();
        assertThat(driversRequest.getPath()).contains("session_key=9158");
        assertThat(driversRequest.getPath()).doesNotContain("latest");
    }

    @Test
    void shouldResolveLatestMeetingKeyAndSubstituteItIntoParams() throws InterruptedException {
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":9158,\"meeting_key\":1210}]")
                .addHeader("Content-Type", "application/json"));
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"circuit_key\":10}]")
                .addHeader("Content-Type", "application/json"));

        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("meeting_key", "latest");

        proxyService.proxy("meetings", params).block();

        mockServer.takeRequest(); // sessions call
        RecordedRequest meetingsRequest = mockServer.takeRequest();
        assertThat(meetingsRequest.getPath()).contains("meeting_key=1210");
        assertThat(meetingsRequest.getPath()).doesNotContain("latest");
    }

    @Test
    void shouldNotCallLatestKeyServiceWhenNoLatestParamsPresent() throws InterruptedException {
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"lap_number\":5}]")
                .addHeader("Content-Type", "application/json"));

        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("session_key", "9158");
        params.add("driver_number", "44");

        proxyService.proxy("laps", params).block();

        // Only one request — the actual proxy call (no /sessions lookup)
        assertThat(mockServer.getRequestCount()).isEqualTo(1);
        RecordedRequest req = mockServer.takeRequest();
        assertThat(req.getPath()).startsWith("/laps");
    }

    // -------------------------------------------------------------------------
    // "latest" key resolution with mocked LatestKeyService
    // -------------------------------------------------------------------------

    @Test
    void shouldCallResolveLatestSessionKeyWhenSessionKeyIsLatest() {
        when(latestKeyService.resolveLatestSessionKey()).thenReturn(Mono.just(9158));
        when(mockCacheManager.getCache(CacheConfig.PROXY_CACHE)).thenReturn(null);

        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));

        ProxyService proxyService = new ProxyService(webClient, latestKeyService, mockCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("session_key", "latest");

        proxyService.proxy("laps", params).block();

        verify(latestKeyService).resolveLatestSessionKey();
        verify(latestKeyService, never()).resolveLatestMeetingKey();
    }

    @Test
    void shouldCallResolveLatestMeetingKeyWhenMeetingKeyIsLatest() {
        when(latestKeyService.resolveLatestMeetingKey()).thenReturn(Mono.just(1210));
        when(mockCacheManager.getCache(CacheConfig.PROXY_CACHE)).thenReturn(null);

        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));

        ProxyService proxyService = new ProxyService(webClient, latestKeyService, mockCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("meeting_key", "latest");

        proxyService.proxy("meetings", params).block();

        verify(latestKeyService).resolveLatestMeetingKey();
        verify(latestKeyService, never()).resolveLatestSessionKey();
    }

    @Test
    void shouldCallBothResolutionsWhenBothKeysAreLatest() {
        when(latestKeyService.resolveLatestSessionKey()).thenReturn(Mono.just(9158));
        when(latestKeyService.resolveLatestMeetingKey()).thenReturn(Mono.just(1210));
        when(mockCacheManager.getCache(CacheConfig.PROXY_CACHE)).thenReturn(null);

        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));

        ProxyService proxyService = new ProxyService(webClient, latestKeyService, mockCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("session_key", "latest");
        params.add("meeting_key", "latest");

        proxyService.proxy("laps", params).block();

        verify(latestKeyService).resolveLatestSessionKey();
        verify(latestKeyService).resolveLatestMeetingKey();
    }

    // -------------------------------------------------------------------------
    // Cache interaction — using mocked CacheManager
    // -------------------------------------------------------------------------

    @Test
    void shouldUseCachedValueWhenCacheHitOccurs() {
        List<Map<String, Object>> cachedData = List.of(Map.of("driver_number", 44));
        when(mockCacheManager.getCache(CacheConfig.PROXY_CACHE)).thenReturn(mockCache);
        when(mockCache.get(anyString())).thenReturn(mockValueWrapper);
        when(mockValueWrapper.get()).thenReturn(cachedData);

        ProxyService proxyService = new ProxyService(webClient, latestKeyService, mockCacheManager);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("session_key", "9158");

        StepVerifier.create(proxyService.proxy("laps", params))
                .expectNext(cachedData)
                .verifyComplete();

        // Upstream should NOT have been called
        assertThat(mockServer.getRequestCount()).isZero();
    }

    @Test
    void shouldHandleNullCacheGracefullyWithoutThrowingNpe() {
        // CacheManager returns null cache → must still function
        when(mockCacheManager.getCache(CacheConfig.PROXY_CACHE)).thenReturn(null);

        mockServer.enqueue(new MockResponse()
                .setBody("[{\"lap_number\":1}]")
                .addHeader("Content-Type", "application/json"));

        ProxyService proxyService = new ProxyService(webClient, latestKeyService, mockCacheManager);

        StepVerifier.create(proxyService.proxy("laps", new LinkedMultiValueMap<>()))
                .assertNext(list -> assertThat(list).hasSize(1))
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Upstream error propagation
    // -------------------------------------------------------------------------

    @Test
    void shouldPropagateErrorWhenUpstreamReturns500() {
        mockServer.enqueue(new MockResponse().setResponseCode(500));

        LatestKeyService lks = new LatestKeyService(webClient);
        ProxyService proxyService = new ProxyService(webClient, lks, realCacheManager);

        StepVerifier.create(proxyService.proxy("laps", new LinkedMultiValueMap<>()))
                .expectError()
                .verify();
    }
}
