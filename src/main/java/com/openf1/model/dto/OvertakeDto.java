package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "On-track overtake events")
public record OvertakeDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer overtakingDriverNumber,
        Integer overtakenDriverNumber,
        String date,
        Integer position
) {}
