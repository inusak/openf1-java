package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Team radio recordings")
public record TeamRadioDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer driverNumber,
        String date,
        String recordingUrl
) {}
