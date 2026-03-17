package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Race/session position data")
public record PositionDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer driverNumber,
        String date,
        Integer position
) {}
