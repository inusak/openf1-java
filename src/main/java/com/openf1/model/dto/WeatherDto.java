package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Weather data at the circuit")
public record WeatherDto(
        Integer meetingKey,
        Integer sessionKey,
        String date,
        Double airTemperature,
        Double humidity,
        Double pressure,
        Integer rainfall,
        Double trackTemperature,
        Integer windDirection,
        Double windSpeed
) {}
