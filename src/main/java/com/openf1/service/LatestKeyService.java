package com.openf1.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Year;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Resolves "session_key=latest" and "meeting_key=latest" to actual numeric keys
 * by querying the upstream API for the most recent session.
 */
@Service
public class LatestKeyService {

    private static final Logger log = LoggerFactory.getLogger(LatestKeyService.class);

    private final WebClient webClient;

    public LatestKeyService(@Qualifier("openF1WebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public Mono<Integer> resolveLatestSessionKey() {
        return fetchLatestSession()
                .map(session -> {
                    Object key = session.get("session_key");
                    if (key instanceof Number num) return num.intValue();
                    throw new IllegalStateException("No session_key in: " + session);
                })
                .doOnSuccess(k -> log.debug("Resolved latest session_key={}", k))
                .doOnError(e -> log.warn("Failed to resolve latest session_key: {}", e.getMessage()));
    }

    public Mono<Integer> resolveLatestMeetingKey() {
        return fetchLatestSession()
                .map(session -> {
                    Object key = session.get("meeting_key");
                    if (key instanceof Number num) return num.intValue();
                    throw new IllegalStateException("No meeting_key in: " + session);
                })
                .doOnSuccess(k -> log.debug("Resolved latest meeting_key={}", k));
    }

    @SuppressWarnings("unchecked")
    private Mono<Map<String, Object>> fetchLatestSession() {
        int year = Year.now().getValue();
        // Try current year first, fall back to previous year
        return webClient.get()
                .uri("/sessions?year=" + year)
                .retrieve()
                .bodyToFlux(Map.class)
                .map(m -> (Map<String, Object>) m)
                .collectList()
                .flatMap(sessions -> {
                    if (sessions.isEmpty()) {
                        // Try previous year
                        return webClient.get()
                                .uri("/sessions?year=" + (year - 1))
                                .retrieve()
                                .bodyToFlux(Map.class)
                                .map(m -> (Map<String, Object>) m)
                                .collectList();
                    }
                    return Mono.just(sessions);
                })
                .map(sessions -> sessions.stream()
                        .max(Comparator.comparingInt(s -> {
                            Object k = s.get("session_key");
                            return k instanceof Number n ? n.intValue() : 0;
                        }))
                        .orElseThrow(() -> new IllegalStateException("No sessions found")));
    }
}
