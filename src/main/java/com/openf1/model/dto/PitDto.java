package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Pit stop data")
public record PitDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer lapNumber,
        Integer driverNumber,
        String date,
        Double laneDuration,
        Double stopDuration
) {}
