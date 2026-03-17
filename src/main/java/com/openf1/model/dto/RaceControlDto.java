package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Race control messages (flags, safety car, etc.)")
public record RaceControlDto(
        Integer meetingKey,
        Integer sessionKey,
        String date,
        Integer driverNumber,
        Integer lapNumber,
        String category,
        String flag,
        String scope,
        Integer sector,
        String qualifyingPhase,
        String message
) {}
