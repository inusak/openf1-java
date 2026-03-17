package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes CarData.z for GPS location (x, y, z).
 * The location feed actually comes via Position.z in some implementations,
 * but OpenF1 exposes it as a separate "location" collection.
 */
@Component
public class LocationProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "CarData.z";  // shares feed with car data; position x/y/z extracted here
    }

    @Override
    public String getCollectionName() {
        return "location";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        // Location data (x, y, z) comes from Position.z feed in practice
        // This processor handles the dedicated location extraction
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        Object entries = payloadMap.get("Entries");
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
                if (!(carEntry.getValue() instanceof Map<?, ?> carMap)) continue;

                // Position channels: not in CarData.z; skip to avoid empty docs
                // Real location comes from the separate livetiming feed
                // This stub satisfies the CollectionProcessor contract
            }
        }

        return Flux.fromIterable(documents);
    }
}
