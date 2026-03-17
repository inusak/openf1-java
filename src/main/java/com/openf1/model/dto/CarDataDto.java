package com.openf1.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Car telemetry data sampled at ~3.7Hz")
public record CarDataDto(
        @Schema(description = "Meeting identifier") Integer meetingKey,
        @Schema(description = "Session identifier") Integer sessionKey,
        @Schema(description = "Driver number") Integer driverNumber,
        @Schema(description = "UTC timestamp of the sample") String date,
        @Schema(description = "Engine RPM") Integer rpm,
        @Schema(description = "Speed in km/h") Integer speed,
        @Schema(description = "Current gear (0 = neutral)") Integer nGear,
        @Schema(description = "Throttle percentage 0-100") Integer throttle,
        @Schema(description = "Brake applied (0 or 1)") Integer brake,
        @Schema(description = "DRS status (0=closed, 8=open, 10/12/14=eligible)") Integer drs
) {}
