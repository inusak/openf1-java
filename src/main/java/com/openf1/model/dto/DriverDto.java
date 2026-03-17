package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Driver information for a session")
public record DriverDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer driverNumber,
        String broadcastName,
        String fullName,
        String nameAcronym,
        String teamName,
        String teamColour,
        String firstName,
        String lastName,
        String headshotUrl,
        String countryCode
) {}
