package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes OvertakeCollection SignalR messages.
 */
@Component
public class OvertakesProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "OvertakeCollection";
    }

    @Override
    public String getCollectionName() {
        return "overtakes";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        Object overtakes = payloadMap.get("Overtakes");
        if (!(overtakes instanceof List<?> overtakeList)) {
            return Flux.empty();
        }

        for (Object overtake : overtakeList) {
            if (!(overtake instanceof Map<?, ?> overtakeMap)) continue;

            Map<String, Object> doc = new HashMap<>();
            doc.put("session_key", sessionKey);
            doc.put("meeting_key", meetingKey);
            doc.put("date", getString(overtakeMap, "UtcTime"));
            doc.put("overtaking_driver_number", parseInt(getString(overtakeMap, "OvertakingRacingNumber")));
            doc.put("overtaken_driver_number", parseInt(getString(overtakeMap, "OvertakenRacingNumber")));
            doc.put("position", getInt(overtakeMap, "NewPosition"));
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
