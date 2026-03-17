package com.openf1.livetiming.collections;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes CarData.z SignalR messages.
 * Mirrors Python's CarData collection processor.
 */
@Component
public class CarDataProcessor implements CollectionProcessor {

    private static final Logger log = LoggerFactory.getLogger(CarDataProcessor.class);

    @Override
    public String getTopic() {
        return "CarData.z";
    }

    @Override
    public String getCollectionName() {
        return "car_data";
    }

    @Override
    @SuppressWarnings("unchecked")
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();

        // CarData.z format: { "Entries": [ { "Utc": "...", "Cars": { "driverNum": { "Channels": {...} } } } ] }
        Object entries = ((Map<?, ?>) payloadMap).get("Entries");
        if (!(entries instanceof List<?> entryList)) {
            return Flux.empty();
        }

        for (Object entry : entryList) {
            if (!(entry instanceof Map<?, ?> entryMap)) continue;

            String utc = (String) entryMap.get("Utc");
            Object cars = entryMap.get("Cars");
            if (!(cars instanceof Map<?, ?> carsMap)) continue;

            for (Map.Entry<?, ?> carEntry : carsMap.entrySet()) {
                String driverNum = carEntry.getKey().toString();
                Object carData = carEntry.getValue();
                if (!(carData instanceof Map<?, ?> carMap)) continue;

                Object channels = carMap.get("Channels");
                if (!(channels instanceof Map<?, ?> channelsMap)) continue;

                Map<String, Object> doc = new HashMap<>();
                doc.put("session_key", sessionKey);
                doc.put("meeting_key", meetingKey);
                doc.put("driver_number", parseDriverNumber(driverNum));
                doc.put("date", utc != null ? utc : timestamp);
                doc.put("rpm", getInt(channelsMap, "0"));
                doc.put("speed", getInt(channelsMap, "2"));
                doc.put("n_gear", getInt(channelsMap, "3"));
                doc.put("throttle", getInt(channelsMap, "4"));
                doc.put("brake", getInt(channelsMap, "5"));
                doc.put("drs", getInt(channelsMap, "45"));
                documents.add(doc);
            }
        }

        return Flux.fromIterable(documents);
    }

    private Integer parseDriverNumber(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer getInt(Map<?, ?> map, String key) {
        Object val = map.get(key);
        if (val instanceof Number n) return n.intValue();
        return null;
    }
}
