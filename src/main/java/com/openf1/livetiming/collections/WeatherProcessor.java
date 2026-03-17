package com.openf1.livetiming.collections;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes WeatherData SignalR messages.
 */
@Component
public class WeatherProcessor implements CollectionProcessor {

    @Override
    public String getTopic() {
        return "WeatherData";
    }

    @Override
    public String getCollectionName() {
        return "weather";
    }

    @Override
    public Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                              String timestamp, Object payload) {
        if (!(payload instanceof Map<?, ?> payloadMap)) {
            return Flux.empty();
        }

        Map<String, Object> doc = new HashMap<>();
        doc.put("session_key", sessionKey);
        doc.put("meeting_key", meetingKey);
        doc.put("date", timestamp);
        doc.put("air_temperature", getDouble(payloadMap, "AirTemp"));
        doc.put("humidity", getDouble(payloadMap, "Humidity"));
        doc.put("pressure", getDouble(payloadMap, "Pressure"));
        doc.put("rainfall", getInt(payloadMap, "Rainfall"));
        doc.put("track_temperature", getDouble(payloadMap, "TrackTemp"));
        doc.put("wind_direction", getInt(payloadMap, "WindDirection"));
        doc.put("wind_speed", getDouble(payloadMap, "WindSpeed"));

        return Flux.just(doc);
    }

    private Double getDouble(Map<?, ?> map, String key) {
        Object val = map.get(key);
        if (val instanceof Number n) return n.doubleValue();
        if (val instanceof String s && !s.isEmpty()) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private Integer getInt(Map<?, ?> map, String key) {
        Object val = map.get(key);
        if (val instanceof Number n) return n.intValue();
        if (val instanceof String s && !s.isEmpty()) {
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
