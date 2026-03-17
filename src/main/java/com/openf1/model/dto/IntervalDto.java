package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Gap and interval data between drivers")
public record IntervalDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer driverNumber,
        Object gapToLeader,
        Object interval,
        String date
) {}
