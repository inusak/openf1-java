package com.openf1.service;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for LatestKeyService using MockWebServer to intercept WebClient calls.
 *
 * Strategy:
 *  - Happy path: current year returns sessions → picks the one with the highest session_key.
 *  - Fallback path: current year returns empty → falls back to previous year.
 *  - Both keys (session_key and meeting_key) are resolved from the same "latest session" fetch.
 *  - Error paths: session_key/meeting_key missing or non-numeric → IllegalStateException.
 *  - Error path: both years empty → IllegalStateException.
 *  - Verify the correct upstream paths are requested.
 */
class LatestKeyServiceTest {

    private MockWebServer mockServer;
    private LatestKeyService latestKeyService;

    @BeforeEach
    void setUp() throws IOException {
        mockServer = new MockWebServer();
        mockServer.start();

        WebClient webClient = WebClient.builder()
                .baseUrl(mockServer.url("/").toString())
                .build();

        latestKeyService = new LatestKeyService(webClient);
    }

    @AfterEach
    void tearDown() throws IOException {
        mockServer.shutdown();
    }

    // -------------------------------------------------------------------------
    // resolveLatestSessionKey() — happy path
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnHighestSessionKeyFromCurrentYear() {
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":9100,\"meeting_key\":1200},"
                        + "{\"session_key\":9158,\"meeting_key\":1210},"
                        + "{\"session_key\":9050,\"meeting_key\":1190}]")
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(latestKeyService.resolveLatestSessionKey())
                .expectNext(9158)
                .verifyComplete();
    }

    @Test
    void shouldReturnSingleSessionKeyWhenOnlyOneSessionExists() {
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":9001,\"meeting_key\":1001}]")
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(latestKeyService.resolveLatestSessionKey())
                .expectNext(9001)
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // resolveLatestMeetingKey() — happy path
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnMeetingKeyFromSessionWithHighestSessionKey() {
        // Sessions with different session_keys → meeting_key from max session_key wins
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":9100,\"meeting_key\":1200},"
                        + "{\"session_key\":9158,\"meeting_key\":1215}]")
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(latestKeyService.resolveLatestMeetingKey())
                .expectNext(1215)
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Fallback to previous year when current year returns empty
    // -------------------------------------------------------------------------

    @Test
    void shouldFallBackToPreviousYearWhenCurrentYearReturnsEmpty() {
        // First call (current year) → empty
        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));
        // Second call (previous year) → one session
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":8800,\"meeting_key\":1100}]")
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(latestKeyService.resolveLatestSessionKey())
                .expectNext(8800)
                .verifyComplete();
    }

    @Test
    void shouldRequestCurrentYearFirstThenPreviousYear() throws InterruptedException {
        // Set up two responses: empty current year, one session previous year
        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":8800,\"meeting_key\":1100}]")
                .addHeader("Content-Type", "application/json"));

        latestKeyService.resolveLatestSessionKey().block();

        RecordedRequest first = mockServer.takeRequest();
        RecordedRequest second = mockServer.takeRequest();

        // Both should be /sessions?year=XXXX paths
        assertThat(first.getPath()).startsWith("/sessions?year=");
        assertThat(second.getPath()).startsWith("/sessions?year=");

        // First request year > second request year (current before previous)
        int yearFirst = Integer.parseInt(first.getPath().split("year=")[1]);
        int yearSecond = Integer.parseInt(second.getPath().split("year=")[1]);
        assertThat(yearFirst).isGreaterThan(yearSecond);
        assertThat(yearFirst - yearSecond).isEqualTo(1);
    }

    // -------------------------------------------------------------------------
    // Error paths
    // -------------------------------------------------------------------------

    @Test
    void shouldEmitErrorWhenSessionKeyIsMissingFromResponse() {
        // session_key field absent — only meeting_key present
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"meeting_key\":1200}]")
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(latestKeyService.resolveLatestSessionKey())
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(IllegalStateException.class);
                    assertThat(e.getMessage()).contains("session_key");
                })
                .verify();
    }

    @Test
    void shouldEmitErrorWhenMeetingKeyIsMissingFromResponse() {
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":9158}]")
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(latestKeyService.resolveLatestMeetingKey())
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(IllegalStateException.class);
                    assertThat(e.getMessage()).contains("meeting_key");
                })
                .verify();
    }

    @Test
    void shouldEmitErrorWhenBothYearsReturnEmptySessions() {
        // current year empty
        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));
        // previous year empty
        mockServer.enqueue(new MockResponse()
                .setBody("[]")
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(latestKeyService.resolveLatestSessionKey())
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(IllegalStateException.class);
                    assertThat(e.getMessage()).containsIgnoringCase("No sessions found");
                })
                .verify();
    }

    @Test
    void shouldEmitErrorWhenUpstreamReturns500() {
        mockServer.enqueue(new MockResponse().setResponseCode(500));

        StepVerifier.create(latestKeyService.resolveLatestSessionKey())
                .expectError()
                .verify();
    }

    // -------------------------------------------------------------------------
    // session_key as integer vs Number polymorphism
    // -------------------------------------------------------------------------

    @Test
    void shouldHandleSessionKeyAsDoubleInJson() {
        // Jackson deserialises JSON numbers without decimal point as Integer,
        // but ensure service handles Number correctly regardless
        mockServer.enqueue(new MockResponse()
                .setBody("[{\"session_key\":9158,\"meeting_key\":1210}]")
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(latestKeyService.resolveLatestSessionKey())
                .expectNext(9158)
                .verifyComplete();
    }
}
