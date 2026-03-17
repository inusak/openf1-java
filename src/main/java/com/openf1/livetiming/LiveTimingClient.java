package com.openf1.livetiming;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.client.ReactorNettyWebSocketClient;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * WebSocket client for the F1 live timing SignalR feed using Reactor Netty.
 * Only active when openf1.livetiming.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "openf1.livetiming.enabled", havingValue = "true")
public class LiveTimingClient {

    private static final Logger log = LoggerFactory.getLogger(LiveTimingClient.class);

    private static final List<String> TOPICS = List.of(
            "Heartbeat", "CarData.z", "Position.z", "ExtrapolatedClock",
            "TopThree", "TimingStats", "TimingAppData", "WeatherData",
            "TrackStatus", "DriverList", "RaceControlMessages",
            "SessionInfo", "SessionData", "LapCount", "TimingData",
            "PitLaneTimeCollection", "OvertakeCollection", "TeamRadio",
            "ChampionshipPrediction"
    );

    @Value("${openf1.livetiming.url}")
    private String wsUrl;

    private final MessageProcessor messageProcessor;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    private Integer currentSessionKey;
    private Integer currentMeetingKey;

    public LiveTimingClient(MessageProcessor messageProcessor) {
        this.messageProcessor = messageProcessor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void connect() {
        log.info("Connecting to live timing: {}", wsUrl);
        doConnect();
    }

    private void doConnect() {
        ReactorNettyWebSocketClient client = new ReactorNettyWebSocketClient();

        // Outbound sink to send the subscribe message after handshake
        Sinks.Many<String> outbound = Sinks.many().unicast().onBackpressureBuffer();

        client.execute(URI.create(wsUrl), session -> {
            // Send subscribe message
            try {
                Map<String, Object> subscribeMsg = Map.of(
                        "H", "Streaming",
                        "M", "Subscribe",
                        "A", List.of(TOPICS),
                        "I", 1
                );
                String json = objectMapper.writeValueAsString(subscribeMsg);
                outbound.tryEmitNext(json);
            } catch (Exception e) {
                log.error("Failed to build subscribe message: {}", e.getMessage());
            }

            Mono<Void> send = session.send(
                    outbound.asFlux().map(session::textMessage)
            );

            Mono<Void> receive = session.receive()
                    .map(WebSocketMessage::getPayloadAsText)
                    .doOnNext(this::handleRawMessage)
                    .doOnError(e -> log.error("Receive error: {}", e.getMessage()))
                    .then();

            return Mono.zip(send, receive).then();
        })
        .doOnError(e -> {
            log.error("WebSocket error: {}. Reconnecting in 30s", e.getMessage());
            scheduler.schedule(this::doConnect, 30, TimeUnit.SECONDS);
        })
        .subscribe();
    }

    private void handleRawMessage(String payload) {
        if (payload.isEmpty() || "{}".equals(payload)) return;
        try {
            Map<String, Object> msg = objectMapper.readValue(payload, new TypeReference<>() {});
            handleSignalRMessage(msg);
        } catch (Exception e) {
            log.debug("Failed to parse message: {}", e.getMessage());
        }
    }

    private void handleSignalRMessage(Map<String, Object> msg) {
        Object messages = msg.get("M");
        if (!(messages instanceof List<?> msgList)) return;

        for (Object m : msgList) {
            if (!(m instanceof Map<?, ?> mMap)) continue;
            Object args = mMap.get("A");
            if (!(args instanceof List<?> argList) || argList.size() < 2) continue;

            String topic = argList.get(0).toString();
            Object data = argList.get(1);
            String timestamp = argList.size() > 2 ? argList.get(2).toString() : null;

            if ("SessionInfo".equals(topic) && data instanceof Map<?, ?> sessionInfo) {
                updateSessionContext(sessionInfo);
            }

            messageProcessor.process(topic, currentSessionKey, currentMeetingKey, timestamp, data);
        }
    }

    private void updateSessionContext(Map<?, ?> sessionInfo) {
        Object key = sessionInfo.get("Key");
        Object meetingKey = sessionInfo.get("MeetingKey");
        if (key instanceof Number n) currentSessionKey = n.intValue();
        if (meetingKey instanceof Number n) currentMeetingKey = n.intValue();
        log.debug("Session context: session={}, meeting={}", currentSessionKey, currentMeetingKey);
    }
}
