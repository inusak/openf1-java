package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Car GPS position data")
public record LocationDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer driverNumber,
        String date,
        Integer x,
        Integer y,
        Integer z
) {}
