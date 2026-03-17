package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "F1 Grand Prix meeting")
public record MeetingDto(
        Integer meetingKey,
        String meetingName,
        String meetingOfficialName,
        String location,
        Integer countryKey,
        String countryCode,
        String countryName,
        String countryFlag,
        Integer circuitKey,
        String circuitShortName,
        String circuitType,
        String dateStart,
        String dateEnd,
        Integer year,
        String gmtOffset
) {}
