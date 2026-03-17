package com.openf1.controller;

import com.openf1.service.CsvService;
import com.openf1.service.ProxyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.util.MultiValueMap;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Slice tests for QueryController using @WebFluxTest.
 *
 * Strategy:
 *  - Verify each GET endpoint delegates to ProxyService with the correct collection name.
 *  - Verify 200 JSON response on happy path.
 *  - Verify CSV branch: when csv=true, CsvService is called and correct headers are returned.
 *  - Verify POST /{collection} rejects unknown collections with 400.
 *  - Verify POST /{collection} accepts valid collections.
 *  - Verify upstream error → 500 with JSON error body.
 *  - Verify query params are forwarded to ProxyService.
 */
@WebFluxTest(controllers = QueryController.class)
@TestPropertySource(properties = {"openf1.rate-limit.requests=10000", "openf1.rate-limit.seconds=10"})
class QueryControllerTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockBean
    private ProxyService proxyService;

    @MockBean
    private CsvService csvService;

    // -------------------------------------------------------------------------
    // Each GET endpoint routes to the correct collection name
    // -------------------------------------------------------------------------

    @ParameterizedTest(name = "GET /v1/{0} routes to ProxyService with correct collection")
    @ValueSource(strings = {
            "car_data", "drivers", "laps", "sessions", "meetings",
            "intervals", "location", "overtakes", "pit", "position",
            "race_control", "stints", "team_radio", "weather",
            "championship_drivers", "championship_teams"
    })
    void shouldDelegateToProxyServiceWithCorrectCollectionName(String collection) {
        List<Map<String, Object>> mockData = List.of(Map.of("id", 1));
        when(proxyService.proxy(eq(collection), any())).thenReturn(Mono.just(mockData));

        webTestClient.get()
                .uri("/v1/" + collection)
                .exchange()
                .expectStatus().isOk();

        verify(proxyService).proxy(eq(collection), any());
    }

    // -------------------------------------------------------------------------
    // JSON response happy path
    // -------------------------------------------------------------------------

    @Test
    void shouldReturn200WithJsonContentTypeForJsonRequest() {
        List<Map<String, Object>> mockData = List.of(
                Map.of("driver_number", 44, "speed", 320)
        );
        when(proxyService.proxy(eq("car_data"), any())).thenReturn(Mono.just(mockData));

        webTestClient.get()
                .uri("/v1/car_data?session_key=9158")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    void shouldReturnListBodyInJsonResponse() {
        List<Map<String, Object>> mockData = List.of(
                Map.of("lap_number", 1, "driver_number", 44)
        );
        when(proxyService.proxy(eq("laps"), any())).thenReturn(Mono.just(mockData));

        webTestClient.get()
                .uri("/v1/laps?session_key=9158")
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(Map.class)
                .hasSize(1);
    }

    @Test
    void shouldReturnEmptyArrayWhenProxyReturnsEmptyList() {
        when(proxyService.proxy(eq("laps"), any())).thenReturn(Mono.just(List.of()));

        webTestClient.get()
                .uri("/v1/laps")
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(Map.class)
                .hasSize(0);
    }

    // -------------------------------------------------------------------------
    // CSV branch
    // -------------------------------------------------------------------------

    @Test
    void shouldCallCsvServiceAndReturnCsvBodyWhenCsvParamIsTrue() {
        List<Map<String, Object>> mockData = List.of(Map.of("lap_number", 1));
        byte[] csvBytes = "lap_number\n1\n".getBytes(StandardCharsets.UTF_8);

        when(proxyService.proxy(eq("laps"), any())).thenReturn(Mono.just(mockData));

        HttpHeaders csvHeaders = new HttpHeaders();
        csvHeaders.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        csvHeaders.setContentDisposition(ContentDisposition.attachment().filename("laps.csv").build());
        csvHeaders.setContentLength(csvBytes.length);
        when(csvService.toCsvResponse(eq(mockData), eq("laps")))
                .thenReturn(ResponseEntity.ok().headers(csvHeaders).body(csvBytes));

        webTestClient.get()
                .uri("/v1/laps?csv=true")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueMatches(HttpHeaders.CONTENT_TYPE, "text/csv.*")
                .expectHeader().valueMatches(HttpHeaders.CONTENT_DISPOSITION, ".*laps\\.csv.*");

        verify(csvService).toCsvResponse(eq(mockData), eq("laps"));
    }

    @Test
    void shouldNotCallCsvServiceWhenCsvParamIsAbsent() {
        when(proxyService.proxy(eq("laps"), any())).thenReturn(Mono.just(List.of()));

        webTestClient.get()
                .uri("/v1/laps")
                .exchange()
                .expectStatus().isOk();

        verify(csvService, never()).toCsvResponse(any(), any());
    }

    @Test
    void shouldNotCallCsvServiceWhenCsvParamIsFalse() {
        when(proxyService.proxy(eq("laps"), any())).thenReturn(Mono.just(List.of()));

        webTestClient.get()
                .uri("/v1/laps?csv=false")
                .exchange()
                .expectStatus().isOk();

        verify(csvService, never()).toCsvResponse(any(), any());
    }

    // -------------------------------------------------------------------------
    // Error handling — upstream failure
    // -------------------------------------------------------------------------

    @Test
    void shouldReturn500WithErrorBodyWhenProxyServiceThrows() {
        when(proxyService.proxy(eq("laps"), any()))
                .thenReturn(Mono.error(new RuntimeException("upstream unavailable")));

        webTestClient.get()
                .uri("/v1/laps")
                .exchange()
                .expectStatus().is5xxServerError()
                .expectBody(Map.class)
                .value(body -> assertThat(body).containsKey("error"));
    }

    @Test
    void shouldIncludeExceptionMessageInErrorBody() {
        when(proxyService.proxy(eq("sessions"), any()))
                .thenReturn(Mono.error(new RuntimeException("timeout after 5s")));

        webTestClient.get()
                .uri("/v1/sessions")
                .exchange()
                .expectStatus().is5xxServerError()
                .expectBody(Map.class)
                .value(body -> assertThat(body.get("error").toString()).contains("timeout after 5s"));
    }

    // -------------------------------------------------------------------------
    // POST /{collection}
    // -------------------------------------------------------------------------

    @Test
    void shouldReturn400WhenPostCollectionIsUnknown() {
        webTestClient.post()
                .uri("/v1/unknown_collection")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(Map.class)
                .value(body -> assertThat(body).containsKey("error"));
    }

    @Test
    void shouldReturn400ErrorMessageContainingUnknownCollectionName() {
        webTestClient.post()
                .uri("/v1/fake_data")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(Map.class)
                .value(body -> assertThat(body.get("error").toString()).contains("fake_data"));
    }

    @ParameterizedTest(name = "POST /v1/{0} should succeed for valid collection")
    @ValueSource(strings = {
            "car_data", "drivers", "laps", "sessions", "meetings",
            "intervals", "location", "overtakes", "pit", "position",
            "race_control", "stints", "team_radio", "weather",
            "championship_drivers", "championship_teams"
    })
    void shouldAcceptPostRequestForValidCollection(String collection) {
        when(proxyService.proxy(eq(collection), any())).thenReturn(Mono.just(List.of()));

        webTestClient.post()
                .uri("/v1/" + collection)
                .exchange()
                .expectStatus().isOk();
    }

    // -------------------------------------------------------------------------
    // Query params forwarding
    // -------------------------------------------------------------------------

    @Test
    void shouldForwardQueryParamsToProxyService() {
        when(proxyService.proxy(eq("laps"), any())).thenReturn(Mono.just(List.of()));

        webTestClient.get()
                .uri("/v1/laps?session_key=9158&driver_number=44")
                .exchange()
                .expectStatus().isOk();

        verify(proxyService).proxy(eq("laps"), argThat((MultiValueMap<String, String> p) ->
                "9158".equals(p.getFirst("session_key"))
                        && "44".equals(p.getFirst("driver_number"))));
    }

    @Test
    void shouldForwardOperatorSuffixedParamsToProxyService() {
        when(proxyService.proxy(eq("car_data"), any())).thenReturn(Mono.just(List.of()));

        webTestClient.get()
                // Note: URL-encoding of >= as %3E%3D
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/car_data")
                        .queryParam("speed>=", "300")
                        .build())
                .exchange()
                .expectStatus().isOk();

        verify(proxyService).proxy(eq("car_data"), any());
    }
}
