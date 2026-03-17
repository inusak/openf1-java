package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Drivers championship standings snapshot")
public record ChampionshipDriverDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer driverNumber,
        Integer positionStart,
        Integer positionCurrent,
        Double pointsStart,
        Double pointsCurrent
) {}
