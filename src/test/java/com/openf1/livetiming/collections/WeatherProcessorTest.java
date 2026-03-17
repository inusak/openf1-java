package com.openf1.livetiming.collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for WeatherProcessor — no Spring context required.
 *
 * The processor converts a flat WeatherData SignalR payload into a single document.
 * Numeric fields may arrive as Number types or as String representations (from the
 * SignalR JSON feed). Both must be handled.
 *
 * Strategy:
 *  - Happy path: all expected fields present as Numbers → document fields correct.
 *  - String-encoded numerics: "25.4" → 25.4 (Double), "183" → 183 (Integer).
 *  - Empty string for a numeric field → null.
 *  - Non-parseable string → null.
 *  - Absent field → null (map entry still present with null value).
 *  - Wrong payload type → empty Flux.
 *  - Null payload → empty Flux.
 *  - getTopic() and getCollectionName() return correct values.
 */
class WeatherProcessorTest {

    private WeatherProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new WeatherProcessor();
    }

    // -------------------------------------------------------------------------
    // Metadata
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnCorrectTopic() {
        assertThat(processor.getTopic()).isEqualTo("WeatherData");
    }

    @Test
    void shouldReturnCorrectCollectionName() {
        assertThat(processor.getCollectionName()).isEqualTo("weather");
    }

    // -------------------------------------------------------------------------
    // Happy path — numeric values
    // -------------------------------------------------------------------------

    @Test
    void shouldProduceExactlyOneDocumentPerMessage() {
        StepVerifier.create(processor.process(9158, 1210, "2024-03-01T12:00:00", buildNumericPayload()))
                .expectNextCount(1)
                .verifyComplete();
    }

    @Test
    void shouldMapAllNumericFieldsCorrectly() {
        Object payload = buildNumericPayload();

        StepVerifier.create(processor.process(9158, 1210, "2024-03-01T12:00:00", payload))
                .assertNext(doc -> {
                    assertThat(doc).containsEntry("session_key", 9158);
                    assertThat(doc).containsEntry("meeting_key", 1210);
                    assertThat(doc).containsEntry("date", "2024-03-01T12:00:00");
                    assertThat(doc).containsEntry("air_temperature", 25.4);
                    assertThat(doc).containsEntry("humidity", 55.0);
                    assertThat(doc).containsEntry("pressure", 1013.2);
                    assertThat(doc).containsEntry("rainfall", 0);
                    assertThat(doc).containsEntry("track_temperature", 40.1);
                    assertThat(doc).containsEntry("wind_direction", 183);
                    assertThat(doc).containsEntry("wind_speed", 2.5);
                })
                .verifyComplete();
    }

    @Test
    void shouldUseTimestampArgumentAsDateField() {
        String ts = "2024-03-01T14:30:00.456Z";

        StepVerifier.create(processor.process(9158, 1210, ts, buildNumericPayload()))
                .assertNext(doc -> assertThat(doc.get("date")).isEqualTo(ts))
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // String-encoded numeric values
    // -------------------------------------------------------------------------

    @Test
    void shouldParseStringEncodedDoubleForAirTemperature() {
        Map<String, Object> payload = emptyPayload();
        payload.put("AirTemp", "27.8");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat((Double) doc.get("air_temperature")).isEqualTo(27.8))
                .verifyComplete();
    }

    @Test
    void shouldParseStringEncodedIntegerForRainfall() {
        Map<String, Object> payload = emptyPayload();
        payload.put("Rainfall", "1");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat(doc.get("rainfall")).isEqualTo(1))
                .verifyComplete();
    }

    @Test
    void shouldParseStringEncodedIntegerForWindDirection() {
        Map<String, Object> payload = emptyPayload();
        payload.put("WindDirection", "270");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat(doc.get("wind_direction")).isEqualTo(270))
                .verifyComplete();
    }

    @Test
    void shouldParseStringEncodedDoubleForWindSpeed() {
        Map<String, Object> payload = emptyPayload();
        payload.put("WindSpeed", "3.7");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat((Double) doc.get("wind_speed")).isEqualTo(3.7))
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Null / absent / unparseable fields
    // -------------------------------------------------------------------------

    @Test
    void shouldSetFieldToNullWhenAbsentFromPayload() {
        // Empty payload map — all weather fields absent
        StepVerifier.create(processor.process(9158, 1210, "ts", emptyPayload()))
                .assertNext(doc -> {
                    assertThat(doc.get("air_temperature")).isNull();
                    assertThat(doc.get("humidity")).isNull();
                    assertThat(doc.get("pressure")).isNull();
                    assertThat(doc.get("rainfall")).isNull();
                    assertThat(doc.get("track_temperature")).isNull();
                    assertThat(doc.get("wind_direction")).isNull();
                    assertThat(doc.get("wind_speed")).isNull();
                })
                .verifyComplete();
    }

    @Test
    void shouldSetDoubleFieldToNullWhenValueIsEmptyString() {
        Map<String, Object> payload = emptyPayload();
        payload.put("AirTemp", "");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat(doc.get("air_temperature")).isNull())
                .verifyComplete();
    }

    @Test
    void shouldSetIntFieldToNullWhenValueIsEmptyString() {
        Map<String, Object> payload = emptyPayload();
        payload.put("Rainfall", "");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat(doc.get("rainfall")).isNull())
                .verifyComplete();
    }

    @Test
    void shouldSetDoubleFieldToNullWhenValueIsUnparseable() {
        Map<String, Object> payload = emptyPayload();
        payload.put("AirTemp", "N/A");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat(doc.get("air_temperature")).isNull())
                .verifyComplete();
    }

    @Test
    void shouldSetIntFieldToNullWhenValueIsUnparseable() {
        Map<String, Object> payload = emptyPayload();
        payload.put("WindDirection", "NW");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat(doc.get("wind_direction")).isNull())
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Wrong payload types
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnEmptyFluxWhenPayloadIsNotAMap() {
        StepVerifier.create(processor.process(9158, 1210, "ts", "[1,2,3]"))
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyFluxWhenPayloadIsNull() {
        StepVerifier.create(processor.process(9158, 1210, "ts", null))
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyFluxWhenPayloadIsAList() {
        StepVerifier.create(processor.process(9158, 1210, "ts", java.util.List.of()))
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private Map<String, Object> buildNumericPayload() {
        Map<String, Object> p = new HashMap<>();
        p.put("AirTemp", 25.4);
        p.put("Humidity", 55.0);
        p.put("Pressure", 1013.2);
        p.put("Rainfall", 0);
        p.put("TrackTemp", 40.1);
        p.put("WindDirection", 183);
        p.put("WindSpeed", 2.5);
        return p;
    }

    private Map<String, Object> emptyPayload() {
        return new HashMap<>();
    }
}
