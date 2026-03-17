package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "F1 session (Practice, Qualifying, Race, etc.)")
public record SessionDto(
        Integer sessionKey,
        String sessionType,
        String sessionName,
        String dateStart,
        String dateEnd,
        Integer meetingKey,
        Integer circuitKey,
        String circuitShortName,
        Integer countryKey,
        String countryCode,
        String countryName,
        String location,
        String gmtOffset,
        Integer year
) {}
