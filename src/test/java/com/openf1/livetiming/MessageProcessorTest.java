package com.openf1.livetiming;

import com.openf1.livetiming.collections.CollectionProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for MessageProcessor.
 *
 * MessageProcessor routes incoming SignalR topic messages to the correct CollectionProcessors
 * and persists resulting documents via ReactiveMongoTemplate.
 *
 * Strategy:
 *  - Happy path: matching processor is called with correct arguments, document is inserted.
 *  - Unknown topic: no processor called, no MongoDB insert.
 *  - Multiple processors registered for same topic: both are called.
 *  - Processor returns empty Flux: no MongoDB insert attempted.
 *  - Processor emits error: error is swallowed (onErrorResume) and does not propagate.
 *  - MongoDB insert error: also swallowed (onErrorResume).
 *  - Verify processor.process() receives the exact arguments from the dispatch call.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MessageProcessorTest {

    @Mock
    private CollectionProcessor carDataProcessor;

    @Mock
    private CollectionProcessor weatherProcessor;

    @Mock
    private ReactiveMongoTemplate mongoTemplate;

    private MessageProcessor messageProcessor;

    @BeforeEach
    void setUp() {
        when(carDataProcessor.getTopic()).thenReturn("CarData.z");
        when(carDataProcessor.getCollectionName()).thenReturn("car_data");

        when(weatherProcessor.getTopic()).thenReturn("WeatherData");
        when(weatherProcessor.getCollectionName()).thenReturn("weather");

        messageProcessor = new MessageProcessor(
                List.of(carDataProcessor, weatherProcessor), mongoTemplate);
    }

    // -------------------------------------------------------------------------
    // Happy path
    // -------------------------------------------------------------------------

    @Test
    void shouldDelegateToMatchingProcessorWithCorrectArguments() {
        Map<String, Object> doc = Map.of("driver_number", 44);
        when(carDataProcessor.process(eq(9158), eq(1210), eq("2024-03-01T12:00:00"), any()))
                .thenReturn(Flux.just(doc));
        when(mongoTemplate.insert(eq(doc), eq("car_data")))
                .thenReturn(Mono.just(doc));

        messageProcessor.process("CarData.z", 9158, 1210, "2024-03-01T12:00:00", Map.of());

        verify(carDataProcessor).process(eq(9158), eq(1210), eq("2024-03-01T12:00:00"), any());
    }

    @Test
    void shouldInsertDocumentIntoCorrectMongoCollection() throws InterruptedException {
        Map<String, Object> doc = Map.of("air_temperature", 25.4);
        when(weatherProcessor.process(eq(9158), eq(1210), eq("ts"), any()))
                .thenReturn(Flux.just(doc));
        when(mongoTemplate.insert(any(Map.class), eq("weather")))
                .thenReturn(Mono.just(doc));

        messageProcessor.process("WeatherData", 9158, 1210, "ts", Map.of());

        // Give the async subscription time to execute
        Thread.sleep(100);

        verify(mongoTemplate).insert(doc, "weather");
    }

    @Test
    void shouldInsertAllDocumentsEmittedByProcessor() throws InterruptedException {
        Map<String, Object> doc1 = Map.of("driver_number", 44);
        Map<String, Object> doc2 = Map.of("driver_number", 1);
        when(carDataProcessor.process(any(), any(), any(), any()))
                .thenReturn(Flux.just(doc1, doc2));
        when(mongoTemplate.insert(any(Map.class), eq("car_data")))
                .thenReturn(Mono.just(Map.of()));

        messageProcessor.process("CarData.z", 9158, 1210, "ts", Map.of());

        Thread.sleep(100);

        verify(mongoTemplate, times(2)).insert(any(Map.class), eq("car_data"));
    }

    // -------------------------------------------------------------------------
    // Unknown topic
    // -------------------------------------------------------------------------

    @Test
    void shouldNotCallAnyProcessorForUnknownTopic() {
        messageProcessor.process("UnknownTopic", 9158, 1210, "ts", Map.of());

        verify(carDataProcessor, never()).process(any(), any(), any(), any());
        verify(weatherProcessor, never()).process(any(), any(), any(), any());
        verify(mongoTemplate, never()).insert(any(), anyString());
    }

    @Test
    void shouldNotCallProcessorForNullTopic() {
        messageProcessor.process(null, 9158, 1210, "ts", Map.of());

        verify(carDataProcessor, never()).process(any(), any(), any(), any());
        verify(mongoTemplate, never()).insert(any(), anyString());
    }

    // -------------------------------------------------------------------------
    // Multiple processors for same topic
    // -------------------------------------------------------------------------

    @Test
    void shouldCallAllProcessorsWhenMultipleRegisteredForSameTopic() throws InterruptedException {
        CollectionProcessor secondCarProcessor = mock(CollectionProcessor.class);
        when(secondCarProcessor.getTopic()).thenReturn("CarData.z");
        when(secondCarProcessor.getCollectionName()).thenReturn("car_data_archive");

        Map<String, Object> doc = Map.of("driver_number", 44);
        when(carDataProcessor.process(any(), any(), any(), any())).thenReturn(Flux.just(doc));
        when(secondCarProcessor.process(any(), any(), any(), any())).thenReturn(Flux.just(doc));
        when(mongoTemplate.insert(any(Map.class), anyString())).thenReturn(Mono.just(doc));

        MessageProcessor mp = new MessageProcessor(
                List.of(carDataProcessor, secondCarProcessor, weatherProcessor), mongoTemplate);

        mp.process("CarData.z", 9158, 1210, "ts", Map.of());

        Thread.sleep(100);

        verify(carDataProcessor).process(any(), any(), any(), any());
        verify(secondCarProcessor).process(any(), any(), any(), any());
        verify(weatherProcessor, never()).process(any(), any(), any(), any());
    }

    // -------------------------------------------------------------------------
    // Empty Flux from processor
    // -------------------------------------------------------------------------

    @Test
    void shouldNotInsertWhenProcessorReturnsEmptyFlux() throws InterruptedException {
        when(carDataProcessor.process(any(), any(), any(), any())).thenReturn(Flux.empty());

        messageProcessor.process("CarData.z", 9158, 1210, "ts", Map.of());

        Thread.sleep(100);

        verify(mongoTemplate, never()).insert(any(), anyString());
    }

    // -------------------------------------------------------------------------
    // Error resilience
    // -------------------------------------------------------------------------

    @Test
    void shouldNotThrowWhenProcessorEmitsError() {
        when(carDataProcessor.process(any(), any(), any(), any()))
                .thenReturn(Flux.error(new RuntimeException("processor failure")));

        // Must not throw — error should be swallowed by onErrorResume
        messageProcessor.process("CarData.z", 9158, 1210, "ts", Map.of());
    }

    @Test
    void shouldNotThrowWhenMongoInsertFails() throws InterruptedException {
        Map<String, Object> doc = Map.of("driver_number", 44);
        when(carDataProcessor.process(any(), any(), any(), any())).thenReturn(Flux.just(doc));
        when(mongoTemplate.insert(any(Map.class), anyString()))
                .thenReturn(Mono.error(new RuntimeException("mongo down")));

        // Must not throw — error should be swallowed
        messageProcessor.process("CarData.z", 9158, 1210, "ts", Map.of());

        Thread.sleep(100);
        // verify insert was attempted
        verify(mongoTemplate).insert(doc, "car_data");
    }

    @Test
    void shouldContinueProcessingOtherTopicsAfterOneProcessorErrors() throws InterruptedException {
        when(carDataProcessor.process(any(), any(), any(), any()))
                .thenReturn(Flux.error(new RuntimeException("car data error")));

        Map<String, Object> weatherDoc = Map.of("air_temperature", 25.4);
        when(weatherProcessor.process(any(), any(), any(), any()))
                .thenReturn(Flux.just(weatherDoc));
        when(mongoTemplate.insert(any(Map.class), eq("weather")))
                .thenReturn(Mono.just(weatherDoc));

        // Both topics processed independently
        messageProcessor.process("CarData.z", 9158, 1210, "ts", Map.of());
        messageProcessor.process("WeatherData", 9158, 1210, "ts", Map.of());

        Thread.sleep(100);

        verify(mongoTemplate).insert(weatherDoc, "weather");
    }

    // -------------------------------------------------------------------------
    // Argument pass-through verification
    // -------------------------------------------------------------------------

    @Test
    void shouldPassExactSessionAndMeetingKeysToProcessor() {
        when(carDataProcessor.process(eq(7777), eq(888), eq("exact-ts"), any()))
                .thenReturn(Flux.empty());

        messageProcessor.process("CarData.z", 7777, 888, "exact-ts", Map.of());

        verify(carDataProcessor).process(eq(7777), eq(888), eq("exact-ts"), any());
    }
}
