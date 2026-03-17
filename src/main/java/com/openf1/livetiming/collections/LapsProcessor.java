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
 * Processes TimingData SignalR messages for lap timing.
 */
@Component
public class LapsProcessor implements CollectionProcessor {

    private static final Logger log = LoggerFactory.getLogger(LapsProcessor.class);

    @Override
    public String getTopic() {
        return "TimingData";
    }

    @Override
    public String getCollectionName() {
        return "laps";
    }

    @Override
    @SuppressWarnings("unchecked")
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

            Map<String, Object> doc = new HashMap<>();
            doc.put("session_key", sessionKey);
            doc.put("meeting_key", meetingKey);
            doc.put("driver_number", parseInt(driverNum));
            doc.put("date", timestamp);

            Object lapNum = driverData.get("NumberOfLaps");
            if (lapNum instanceof Number n) {
                doc.put("lap_number", n.intValue());
            }

            Object lastLap = driverData.get("LastLapTime");
            if (lastLap instanceof Map<?, ?> lastLapMap) {
                Object value = lastLapMap.get("Value");
                if (value != null) {
                    doc.put("lap_duration", parseDuration(value.toString()));
                }
            }

            Object sectors = driverData.get("Sectors");
            if (sectors instanceof Map<?, ?> sectorsMap) {
                enrichSectors(doc, sectorsMap);
            }

            Object speeds = driverData.get("Speeds");
            if (speeds instanceof Map<?, ?> speedsMap) {
                enrichSpeeds(doc, speedsMap);
            }

            if (doc.containsKey("lap_number")) {
                documents.add(doc);
            }
        }

        return Flux.fromIterable(documents);
    }

    private void enrichSectors(Map<String, Object> doc, Map<?, ?> sectorsMap) {
        for (int i = 0; i < 3; i++) {
            Object sector = sectorsMap.get(String.valueOf(i));
            if (sector instanceof Map<?, ?> sectorMap) {
                Object value = sectorMap.get("Value");
                if (value != null && !value.toString().isEmpty()) {
                    doc.put("duration_sector_" + (i + 1), parseDuration(value.toString()));
                }
            }
        }
    }

    private void enrichSpeeds(Map<String, Object> doc, Map<?, ?> speedsMap) {
        Object i1 = speedsMap.get("I1");
        Object i2 = speedsMap.get("I2");
        Object st = speedsMap.get("ST");

        if (i1 instanceof Map<?, ?> m) doc.put("i1_speed", parseSpeedValue(m));
        if (i2 instanceof Map<?, ?> m) doc.put("i2_speed", parseSpeedValue(m));
        if (st instanceof Map<?, ?> m) doc.put("st_speed", parseSpeedValue(m));
    }

    private Integer parseSpeedValue(Map<?, ?> map) {
        Object val = map.get("Value");
        if (val == null || val.toString().isEmpty()) return null;
        try {
            return Integer.parseInt(val.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Double parseDuration(String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            // Format: "1:23.456" or "23.456"
            if (s.contains(":")) {
                String[] parts = s.split(":");
                return Double.parseDouble(parts[0]) * 60 + Double.parseDouble(parts[1]);
            }
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
