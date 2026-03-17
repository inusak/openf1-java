package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Constructors championship standings snapshot")
public record ChampionshipTeamDto(
        Integer meetingKey,
        Integer sessionKey,
        String teamName,
        Integer positionStart,
        Integer positionCurrent,
        Double pointsStart,
        Double pointsCurrent
) {}
