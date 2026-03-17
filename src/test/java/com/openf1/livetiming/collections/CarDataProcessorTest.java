package com.openf1.livetiming.collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for CarDataProcessor — no Spring context required.
 *
 * The processor transforms raw SignalR CarData.z payloads into per-driver documents.
 * The payload structure is:
 *   { "Entries": [ { "Utc": "...", "Cars": { "44": { "Channels": { "0":rpm, "2":spd,
 *                                                                    "3":gear, "4":thr,
 *                                                                    "5":brake, "45":drs } } } } ] }
 *
 * Strategy:
 *  - Happy path: one entry, one car → one document with all fields mapped correctly.
 *  - Multiple entries produce multiple documents.
 *  - Multiple cars in one entry produce one document each.
 *  - Utc field in entry overrides the timestamp argument for the "date" field.
 *  - Absent Utc falls back to the timestamp argument.
 *  - Non-numeric driver number → driver_number is null (not a crash).
 *  - Missing channels are null (not absent keys).
 *  - Wrong payload type (not a Map) → empty Flux.
 *  - Missing "Entries" key → empty Flux.
 *  - "Entries" is not a List → empty Flux.
 *  - getTopic() and getCollectionName() return correct values.
 */
class CarDataProcessorTest {

    private CarDataProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new CarDataProcessor();
    }

    // -------------------------------------------------------------------------
    // Metadata
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnCorrectTopic() {
        assertThat(processor.getTopic()).isEqualTo("CarData.z");
    }

    @Test
    void shouldReturnCorrectCollectionName() {
        assertThat(processor.getCollectionName()).isEqualTo("car_data");
    }

    // -------------------------------------------------------------------------
    // Happy path
    // -------------------------------------------------------------------------

    @Test
    void shouldProduceOneDocumentForOneEntryWithOneCar() {
        Object payload = buildPayload(List.of(
                buildEntry("2024-03-01T12:00:00", Map.of(
                        "44", buildCar(Map.of("0", 11500, "2", 320, "3", 8, "4", 100, "5", 0, "45", 10))
                ))
        ));

        StepVerifier.create(processor.process(9158, 1210, "2024-03-01T12:00:00", payload))
                .assertNext(doc -> {
                    assertThat(doc).containsEntry("session_key", 9158);
                    assertThat(doc).containsEntry("meeting_key", 1210);
                    assertThat(doc).containsEntry("driver_number", 44);
                    assertThat(doc).containsEntry("date", "2024-03-01T12:00:00");
                    assertThat(doc).containsEntry("rpm", 11500);
                    assertThat(doc).containsEntry("speed", 320);
                    assertThat(doc).containsEntry("n_gear", 8);
                    assertThat(doc).containsEntry("throttle", 100);
                    assertThat(doc).containsEntry("brake", 0);
                    assertThat(doc).containsEntry("drs", 10);
                })
                .verifyComplete();
    }

    @Test
    void shouldUseTelemetryUtcFieldAsDocumentDate() {
        Object payload = buildPayload(List.of(
                buildEntry("2024-03-01T14:30:00.123Z", Map.of(
                        "1", buildCar(Map.of("0", 10000, "2", 280, "3", 6, "4", 75, "5", 0, "45", 0))
                ))
        ));

        StepVerifier.create(processor.process(9158, 1210, "FALLBACK_TS", payload))
                .assertNext(doc -> assertThat(doc.get("date")).isEqualTo("2024-03-01T14:30:00.123Z"))
                .verifyComplete();
    }

    @Test
    void shouldFallBackToTimestampArgumentWhenUtcIsNull() {
        Map<String, Object> entry = new HashMap<>();
        entry.put("Utc", null);
        entry.put("Cars", Map.of(
                "44", buildCar(Map.of("0", 10000, "2", 280, "3", 6, "4", 75, "5", 0, "45", 0))
        ));
        Object payload = buildPayload(List.of(entry));

        StepVerifier.create(processor.process(9158, 1210, "FALLBACK_TS", payload))
                .assertNext(doc -> assertThat(doc.get("date")).isEqualTo("FALLBACK_TS"))
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Multiple entries / cars
    // -------------------------------------------------------------------------

    @Test
    void shouldProduceOneDocumentPerCarInEntry() {
        Object payload = buildPayload(List.of(
                buildEntry("2024-03-01T12:00:00", Map.of(
                        "1",  buildCar(Map.of("0", 10000, "2", 290, "3", 7, "4", 80, "5", 0, "45", 0)),
                        "44", buildCar(Map.of("0", 11500, "2", 310, "3", 8, "4", 95, "5", 0, "45", 10))
                ))
        ));

        StepVerifier.create(processor.process(9158, 1210, "2024-03-01T12:00:00", payload))
                .assertNext(doc -> assertThat(doc.get("driver_number")).isIn(1, 44))
                .assertNext(doc -> assertThat(doc.get("driver_number")).isIn(1, 44))
                .verifyComplete();
    }

    @Test
    void shouldProduceDocumentsForAllEntries() {
        Object payload = buildPayload(List.of(
                buildEntry("2024-03-01T12:00:00", Map.of(
                        "44", buildCar(Map.of("0", 11000, "2", 300, "3", 8, "4", 90, "5", 0, "45", 0))
                )),
                buildEntry("2024-03-01T12:00:01", Map.of(
                        "44", buildCar(Map.of("0", 11200, "2", 305, "3", 8, "4", 100, "5", 0, "45", 0))
                ))
        ));

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .expectNextCount(2)
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Edge cases — non-numeric driver number
    // -------------------------------------------------------------------------

    @Test
    void shouldSetDriverNumberNullWhenDriverKeyIsNonNumeric() {
        Object payload = buildPayload(List.of(
                buildEntry("2024-03-01T12:00:00", Map.of(
                        "UNKNOWN", buildCar(Map.of("0", 10000, "2", 280, "3", 6, "4", 75, "5", 0, "45", 0))
                ))
        ));

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> assertThat(doc.get("driver_number")).isNull())
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Edge cases — missing channels
    // -------------------------------------------------------------------------

    @Test
    void shouldSetChannelToNullWhenChannelKeyAbsent() {
        // Only "0" (rpm) provided — all others absent
        Object payload = buildPayload(List.of(
                buildEntry("2024-03-01T12:00:00", Map.of(
                        "44", buildCar(Map.of("0", 10000))
                ))
        ));

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .assertNext(doc -> {
                    assertThat(doc.get("rpm")).isEqualTo(10000);
                    assertThat(doc.get("speed")).isNull();
                    assertThat(doc.get("n_gear")).isNull();
                    assertThat(doc.get("throttle")).isNull();
                    assertThat(doc.get("brake")).isNull();
                    assertThat(doc.get("drs")).isNull();
                })
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Malformed / unexpected payload types
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnEmptyFluxWhenPayloadIsNotAMap() {
        StepVerifier.create(processor.process(9158, 1210, "ts", "invalid string payload"))
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyFluxWhenPayloadIsNull() {
        StepVerifier.create(processor.process(9158, 1210, "ts", null))
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyFluxWhenEntriesKeyMissing() {
        Object payload = Map.of("Other", "value");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyFluxWhenEntriesIsNotAList() {
        Object payload = Map.of("Entries", "not-a-list");

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyFluxWhenEntriesListIsEmpty() {
        Object payload = buildPayload(List.of());

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .verifyComplete();
    }

    @Test
    void shouldSkipEntryWhenCarsFieldIsNotAMap() {
        Map<String, Object> badEntry = new HashMap<>();
        badEntry.put("Utc", "2024-03-01T12:00:00");
        badEntry.put("Cars", "not-a-map");

        Object payload = buildPayload(List.of(badEntry));

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .verifyComplete();
    }

    @Test
    void shouldSkipCarEntryWhenChannelsFieldIsNotAMap() {
        Map<String, Object> carWithoutChannels = new HashMap<>();
        carWithoutChannels.put("Channels", "not-a-map");

        Object payload = buildPayload(List.of(
                buildEntry("2024-03-01T12:00:00", Map.of("44", carWithoutChannels))
        ));

        StepVerifier.create(processor.process(9158, 1210, "ts", payload))
                .verifyComplete();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private Map<String, Object> buildCar(Map<String, Object> channels) {
        return Map.of("Channels", new HashMap<>(channels));
    }

    private Map<String, Object> buildEntry(String utc, Map<String, Object> cars) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("Utc", utc);
        entry.put("Cars", new HashMap<>(cars));
        return entry;
    }

    private Map<String, Object> buildPayload(List<Object> entries) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("Entries", new ArrayList<>(entries));
        return payload;
    }
}
