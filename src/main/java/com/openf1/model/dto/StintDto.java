package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Tyre stint information")
public record StintDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer stintNumber,
        Integer driverNumber,
        Integer lapStart,
        Integer lapEnd,
        String compound,
        Integer tyreAgeAtStart
) {}
