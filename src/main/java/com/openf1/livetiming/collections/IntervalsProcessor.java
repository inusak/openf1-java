package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes TimingAppData SignalR messages for gap/interval data.
 */
@Component
public class IntervalsProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "TimingAppData";
    }

    @Override
    public String getCollectionName() {
        return "intervals";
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

            Object gapToLeader = driverData.get("GapToLeader");
            Object interval = driverData.get("IntervalToPositionAhead");

            if (gapToLeader == null && interval == null) continue;

            Map<String, Object> doc = new HashMap<>();
            doc.put("session_key", sessionKey);
            doc.put("meeting_key", meetingKey);
            doc.put("driver_number", parseInt(driverNum));
            doc.put("date", timestamp);
            doc.put("gap_to_leader", extractIntervalValue(gapToLeader));
            doc.put("interval", extractIntervalValue(interval));
            documents.add(doc);
        }

        return Flux.fromIterable(documents);
    }

    private Object extractIntervalValue(Object intervalObj) {
        if (intervalObj instanceof Map<?, ?> m) {
            Object val = m.get("Value");
            return val != null ? val.toString() : null;
        }
        return intervalObj != null ? intervalObj.toString() : null;
    }

    private Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
