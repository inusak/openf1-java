package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes TimingAppData for tyre stint information.
 */
@Component
public class StintsProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "TimingAppData";
    }

    @Override
    public String getCollectionName() {
        return "stints";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        Object lines = payloadMap.get("Lines");
        if (!(lines instanceof Map<?, ?> linesMap)) {
            return Flux.empty();
        }

        for (Map.Entry<?, ?> entry : linesMap.entrySet()) {
            String driverNum = entry.getKey().toString();
            if (!(entry.getValue() instanceof Map<?, ?> driverData)) continue;

            Object stints = driverData.get("Stints");
            if (!(stints instanceof Map<?, ?> stintsMap)) continue;

            for (Map.Entry<?, ?> stintEntry : stintsMap.entrySet()) {
                if (!(stintEntry.getValue() instanceof Map<?, ?> stintData)) continue;

                Map<String, Object> doc = new HashMap<>();
                doc.put("session_key", sessionKey);
                doc.put("meeting_key", meetingKey);
                doc.put("driver_number", parseInt(driverNum));

                Object stintNum = stintEntry.getKey();
                if (stintNum instanceof Number n) {
                    doc.put("stint_number", n.intValue());
                } else {
                    doc.put("stint_number", parseInt(stintNum.toString()));
                }

                doc.put("compound", getString(stintData, "Compound"));
                doc.put("tyre_age_at_start", getInt(stintData, "TotalLaps"));
                doc.put("lap_start", getInt(stintData, "StartLaps"));
                doc.put("lap_end", getInt(stintData, "EndLaps"));

                if (doc.get("compound") != null) {
                    documents.add(doc);
                }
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
