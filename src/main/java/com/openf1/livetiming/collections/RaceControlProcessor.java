package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes RaceControlMessages SignalR messages.
 */
@Component
public class RaceControlProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "RaceControlMessages";
    }

    @Override
    public String getCollectionName() {
        return "race_control";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        Object messages = payloadMap.get("Messages");
        if (!(messages instanceof Map<?, ?> messagesMap)) {
            return Flux.empty();
        }

        for (Map.Entry<?, ?> entry : messagesMap.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> msgData)) continue;

            Map<String, Object> doc = new HashMap<>();
            doc.put("session_key", sessionKey);
            doc.put("meeting_key", meetingKey);
            doc.put("date", getString(msgData, "Utc"));
            doc.put("message", getString(msgData, "Message"));
            doc.put("flag", getString(msgData, "Flag"));
            doc.put("category", getString(msgData, "Category"));
            doc.put("scope", getString(msgData, "Scope"));
            doc.put("sector", getInt(msgData, "Sector"));
            doc.put("lap_number", getInt(msgData, "Lap"));
            doc.put("driver_number", parseInt(getString(msgData, "RacingNumber")));
            doc.put("qualifying_phase", getString(msgData, "Mode"));
            documents.add(doc);
        }

        return Flux.fromIterable(documents);
    }

    private String getString(Map<?, ?> map, String key) {
        Object val = map.get(key);
        return val != null ? val.toString() : null;
    }

    private Integer getInt(Map<?, ?> map, String key) {
        Object val = map.get(key);
        if (val instanceof Number n) return n.intValue();
        return null;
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
