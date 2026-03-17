package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes TeamRadio SignalR messages.
 */
@Component
public class TeamRadioProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "TeamRadio";
    }

    @Override
    public String getCollectionName() {
        return "team_radio";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        Object captures = payloadMap.get("Captures");
        if (!(captures instanceof List<?> captureList)) {
            return Flux.empty();
        }

        for (Object capture : captureList) {
            if (!(capture instanceof Map<?, ?> captureMap)) continue;

            Map<String, Object> doc = new HashMap<>();
            doc.put("session_key", sessionKey);
            doc.put("meeting_key", meetingKey);
            doc.put("driver_number", parseInt(getString(captureMap, "RacingNumber")));
            doc.put("date", getString(captureMap, "Utc"));
            doc.put("recording_url", getString(captureMap, "Path"));
            documents.add(doc);
        }

        return Flux.fromIterable(documents);
    }

    private String getString(Map<?, ?> map, String key) {
        Object val = map.get(key);
        return val != null ? val.toString() : null;
    }

    private Integer parseInt(String s) {
        if (s == null) return null;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
