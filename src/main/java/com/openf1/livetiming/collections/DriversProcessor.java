package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes DriverList SignalR messages.
 */
@Component
public class DriversProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "DriverList";
    }

    @Override
    public String getCollectionName() {
        return "drivers";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();

        for (Map.Entry<?, ?> entry : payloadMap.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> driverData)) continue;

            Map<String, Object> doc = new HashMap<>();
            doc.put("session_key", sessionKey);
            doc.put("meeting_key", meetingKey);
            doc.put("driver_number", parseInt(entry.getKey().toString()));
            doc.put("broadcast_name", getString(driverData, "BroadcastName"));
            doc.put("full_name", getString(driverData, "FullName"));
            doc.put("name_acronym", getString(driverData, "Tla"));
            doc.put("team_name", getString(driverData, "TeamName"));
            doc.put("team_colour", getString(driverData, "TeamColour"));
            doc.put("first_name", getString(driverData, "FirstName"));
            doc.put("last_name", getString(driverData, "LastName"));
            doc.put("headshot_url", getString(driverData, "HeadshotUrl"));
            doc.put("country_code", getString(driverData, "CountryCode"));
            documents.add(doc);
        }

        return Flux.fromIterable(documents);
    }

    private String getString(Map<?, ?> map, String key) {
        Object val = map.get(key);
        return val != null ? val.toString() : null;
    }

    private Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
