package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Lap timing data")
public record LapDto(
        Integer meetingKey,
        Integer sessionKey,
        Integer driverNumber,
        Integer lapNumber,
        String dateStart,
        Double durationSector1,
        Double durationSector2,
        Double durationSector3,
        Integer i1Speed,
        Integer i2Speed,
        Boolean isPitOutLap,
        Double lapDuration,
        List<Integer> segmentsSector1,
        List<Integer> segmentsSector2,
        List<Integer> segmentsSector3,
        Integer stSpeed
) {}
