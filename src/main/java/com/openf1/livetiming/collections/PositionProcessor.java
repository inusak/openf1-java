package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes Position.z SignalR messages.
 */
@Component
public class PositionProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "Position.z";
    }

    @Override
    public String getCollectionName() {
        return "position";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        Object entries = payloadMap.get("Position");
        if (!(entries instanceof List<?> entryList)) {
            return Flux.empty();
        }

        for (Object entry : entryList) {
            if (!(entry instanceof Map<?, ?> entryMap)) continue;
            String utc = getString(entryMap, "Timestamp");
            Object entries2 = entryMap.get("Entries");
            if (!(entries2 instanceof Map<?, ?> entriesMap)) continue;

            for (Map.Entry<?, ?> driverEntry : entriesMap.entrySet()) {
                String driverNum = driverEntry.getKey().toString();
                if (!(driverEntry.getValue() instanceof Map<?, ?> driverData)) continue;

                Map<String, Object> doc = new HashMap<>();
                doc.put("session_key", sessionKey);
                doc.put("meeting_key", meetingKey);
                doc.put("driver_number", parseInt(driverNum));
                doc.put("date", utc != null ? utc : timestamp);
                doc.put("position", getInt(driverData, "Status"));
                // X, Y, Z from position data (used for track position)
                doc.put("x", getInt(driverData, "X"));
                doc.put("y", getInt(driverData, "Y"));
                doc.put("z", getInt(driverData, "Z"));
                documents.add(doc);
            }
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
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
