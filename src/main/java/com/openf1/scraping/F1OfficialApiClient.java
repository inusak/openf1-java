package com.openf1.scraping;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

/**
 * Calls api.formula1.com to retrieve the official event schedule.
 */
@Component
public class F1OfficialApiClient {

    private static final Logger log = LoggerFactory.getLogger(F1OfficialApiClient.class);

    private final WebClient webClient;

    public F1OfficialApiClient(
            @Value("${openf1.f1official.base-url}") String baseUrl,
            @Value("${openf1.f1official.api-key:}") String apiKey,
            WebClient.Builder builder) {
        this.webClient = builder
                .baseUrl(baseUrl)
                .defaultHeader("apiKey", apiKey)
                .defaultHeader("locale", "en")
                .build();
    }

    @SuppressWarnings("unchecked")
    public Flux<Map<String, Object>> fetchEvents(int year) {
        return webClient.get()
                .uri("/editorial-eventlisting/events?season=" + year)
                .retrieve()
                .bodyToMono(Map.class)
                .flatMapMany(response -> {
                    Object events = response.get("Events");
                    if (events instanceof List<?> list) {
                        return Flux.fromIterable((List<Map<String, Object>>) list);
                    }
                    log.warn("Unexpected response structure from F1 official API: {}", response.keySet());
                    return Flux.empty();
                })
                .doOnError(e -> log.error("Failed to fetch F1 events for {}: {}", year, e.getMessage()));
    }

    @SuppressWarnings("unchecked")
    public Flux<Map<String, Object>> fetchSessions(String meetingId) {
        return webClient.get()
                .uri("/editorial-eventlisting/events/" + meetingId + "/sessions")
                .retrieve()
                .bodyToMono(Map.class)
                .flatMapMany(response -> {
                    Object sessions = response.get("Sessions");
                    if (sessions instanceof List<?> list) {
                        return Flux.fromIterable((List<Map<String, Object>>) list);
                    }
                    return Flux.empty();
                })
                .doOnError(e -> log.error("Failed to fetch sessions for meeting {}: {}", meetingId, e.getMessage()));
    }
}
