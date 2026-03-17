package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes PitLaneTimeCollection SignalR messages.
 */
@Component
public class PitProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "PitLaneTimeCollection";
    }

    @Override
    public String getCollectionName() {
        return "pit";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        Object lines = payloadMap.get("PitTimes");
        if (!(lines instanceof Map<?, ?> linesMap)) {
            return Flux.empty();
        }

        for (Map.Entry<?, ?> entry : linesMap.entrySet()) {
            String driverNum = entry.getKey().toString();
            if (!(entry.getValue() instanceof Map<?, ?> pitData)) continue;

            Map<String, Object> doc = new HashMap<>();
            doc.put("session_key", sessionKey);
            doc.put("meeting_key", meetingKey);
            doc.put("driver_number", parseInt(driverNum));
            doc.put("date", timestamp);

            Object lap = pitData.get("Lap");
            if (lap instanceof Number n) doc.put("lap_number", n.intValue());

            Object duration = pitData.get("Duration");
            if (duration != null) doc.put("stop_duration", parseDouble(duration.toString()));

            Object inLane = pitData.get("InLane");
            if (inLane != null) doc.put("lane_duration", parseDouble(inLane.toString()));

            documents.add(doc);
        }

        return Flux.fromIterable(documents);
    }

    private Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Double parseDouble(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
