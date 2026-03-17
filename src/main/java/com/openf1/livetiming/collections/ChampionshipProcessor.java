package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes ChampionshipPrediction SignalR messages for both driver and team standings.
 * Produces documents for both "championship_drivers" and "championship_teams" collections,
 * but this processor is bound to drivers. A separate routing in MessageProcessor handles teams.
 */
@Component
public class ChampionshipProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "ChampionshipPrediction";
    }

    @Override
    public String getCollectionName() {
        return "championship_drivers";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        Object drivers = payloadMap.get("Drivers");
        if (drivers instanceof Map<?, ?> driversMap) {
            for (Map.Entry<?, ?> entry : driversMap.entrySet()) {
                if (!(entry.getValue() instanceof Map<?, ?> driverData)) continue;

                Map<String, Object> doc = new HashMap<>();
                doc.put("session_key", sessionKey);
                doc.put("meeting_key", meetingKey);
                doc.put("driver_number", parseInt(entry.getKey().toString()));
                doc.put("position_start", getInt(driverData, "RacingNumber"));
                doc.put("position_current", getInt(driverData, "CurrentPosition"));
                doc.put("points_start", getDouble(driverData, "PreviousPoints"));
                doc.put("points_current", getDouble(driverData, "Points"));
                documents.add(doc);
            }
        }

        return Flux.fromIterable(documents);
    }

    private Integer getInt(Map<?, ?> map, String key) {
        Object val = map.get(key);
        if (val instanceof Number n) return n.intValue();
        return null;
    }

    private Double getDouble(Map<?, ?> map, String key) {
        Object val = map.get(key);
        if (val instanceof Number n) return n.doubleValue();
        if (val instanceof String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException e) {
                return null;
            }
        }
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
