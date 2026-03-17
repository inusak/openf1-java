package com.openf1.controller;

import com.openf1.model.dto.*;
import com.openf1.service.CsvService;
import com.openf1.service.ProxyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/v1")
@Tag(name = "OpenF1 Query API", description = "Query real-time and historical F1 data")
public class QueryController {

    private static final Logger log = LoggerFactory.getLogger(QueryController.class);

    private static final Set<String> VALID_COLLECTIONS = Set.of(
            "car_data", "drivers", "intervals", "laps", "location",
            "meetings", "overtakes", "pit", "position", "race_control",
            "sessions", "stints", "team_radio", "weather",
            "championship_drivers", "championship_teams"
    );

    private final ProxyService proxyService;
    private final CsvService csvService;

    public QueryController(ProxyService proxyService, CsvService csvService) {
        this.proxyService = proxyService;
        this.csvService = csvService;
    }

    // ---- Per-collection endpoints (typed schema for Swagger, Object body at runtime) ----

    @GetMapping("/car_data")
    @Operation(summary = "Car telemetry — RPM, speed, gear, throttle, brake, DRS at ~3.7 Hz",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = CarDataDto.class)))))
    public Mono<ResponseEntity<Object>> carData(@RequestParam MultiValueMap<String, String> p) {
        return proxy("car_data", p);
    }

    @GetMapping("/drivers")
    @Operation(summary = "Driver info per session",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = DriverDto.class)))))
    public Mono<ResponseEntity<Object>> drivers(@RequestParam MultiValueMap<String, String> p) {
        return proxy("drivers", p);
    }

    @GetMapping("/laps")
    @Operation(summary = "Lap timing data",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = LapDto.class)))))
    public Mono<ResponseEntity<Object>> laps(@RequestParam MultiValueMap<String, String> p) {
        return proxy("laps", p);
    }

    @GetMapping("/sessions")
    @Operation(summary = "Session info (Practice, Qualifying, Race)",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = SessionDto.class)))))
    public Mono<ResponseEntity<Object>> sessions(@RequestParam MultiValueMap<String, String> p) {
        return proxy("sessions", p);
    }

    @GetMapping("/meetings")
    @Operation(summary = "Grand Prix meeting info",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = MeetingDto.class)))))
    public Mono<ResponseEntity<Object>> meetings(@RequestParam MultiValueMap<String, String> p) {
        return proxy("meetings", p);
    }

    @GetMapping("/intervals")
    @Operation(summary = "Gap and interval data",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = IntervalDto.class)))))
    public Mono<ResponseEntity<Object>> intervals(@RequestParam MultiValueMap<String, String> p) {
        return proxy("intervals", p);
    }

    @GetMapping("/location")
    @Operation(summary = "Car GPS coordinates (x, y, z)",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = LocationDto.class)))))
    public Mono<ResponseEntity<Object>> location(@RequestParam MultiValueMap<String, String> p) {
        return proxy("location", p);
    }

    @GetMapping("/overtakes")
    @Operation(summary = "On-track overtake events",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = OvertakeDto.class)))))
    public Mono<ResponseEntity<Object>> overtakes(@RequestParam MultiValueMap<String, String> p) {
        return proxy("overtakes", p);
    }

    @GetMapping("/pit")
    @Operation(summary = "Pit stop data",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = PitDto.class)))))
    public Mono<ResponseEntity<Object>> pit(@RequestParam MultiValueMap<String, String> p) {
        return proxy("pit", p);
    }

    @GetMapping("/position")
    @Operation(summary = "Race position data",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = PositionDto.class)))))
    public Mono<ResponseEntity<Object>> position(@RequestParam MultiValueMap<String, String> p) {
        return proxy("position", p);
    }

    @GetMapping("/race_control")
    @Operation(summary = "Race control messages (flags, safety car, DRS zones)",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = RaceControlDto.class)))))
    public Mono<ResponseEntity<Object>> raceControl(@RequestParam MultiValueMap<String, String> p) {
        return proxy("race_control", p);
    }

    @GetMapping("/stints")
    @Operation(summary = "Tyre stint information",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = StintDto.class)))))
    public Mono<ResponseEntity<Object>> stints(@RequestParam MultiValueMap<String, String> p) {
        return proxy("stints", p);
    }

    @GetMapping("/team_radio")
    @Operation(summary = "Team radio recordings",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = TeamRadioDto.class)))))
    public Mono<ResponseEntity<Object>> teamRadio(@RequestParam MultiValueMap<String, String> p) {
        return proxy("team_radio", p);
    }

    @GetMapping("/weather")
    @Operation(summary = "Weather data at the circuit",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = WeatherDto.class)))))
    public Mono<ResponseEntity<Object>> weather(@RequestParam MultiValueMap<String, String> p) {
        return proxy("weather", p);
    }

    @GetMapping("/championship_drivers")
    @Operation(summary = "Drivers championship standings snapshots",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = ChampionshipDriverDto.class)))))
    public Mono<ResponseEntity<Object>> championshipDrivers(@RequestParam MultiValueMap<String, String> p) {
        return proxy("championship_drivers", p);
    }

    @GetMapping("/championship_teams")
    @Operation(summary = "Constructors championship standings snapshots",
        responses = @ApiResponse(responseCode = "200", content = @Content(
            array = @ArraySchema(schema = @Schema(implementation = ChampionshipTeamDto.class)))))
    public Mono<ResponseEntity<Object>> championshipTeams(@RequestParam MultiValueMap<String, String> p) {
        return proxy("championship_teams", p);
    }

    @PostMapping("/{collection}")
    @Operation(summary = "Query any collection (POST)", description = "Same as GET — accepts filters as query params")
    public Mono<ResponseEntity<Object>> queryPost(
            @PathVariable String collection,
            @RequestParam MultiValueMap<String, String> params) {
        if (!VALID_COLLECTIONS.contains(collection)) {
            return Mono.just(ResponseEntity.badRequest()
                    .body((Object) Map.of("error", "Unknown collection: " + collection)));
        }
        return proxy(collection, params);
    }

    // ---- Core proxy logic ----

    private Mono<ResponseEntity<Object>> proxy(String collection, MultiValueMap<String, String> params) {
        boolean wantCsv = "true".equalsIgnoreCase(params.getFirst("csv"));

        return proxyService.proxy(collection, params)
                .map(data -> {
                    if (wantCsv) {
                        ResponseEntity<byte[]> csv = csvService.toCsvResponse(data, collection);
                        return ResponseEntity.status(csv.getStatusCode())
                                .headers(csv.getHeaders())
                                .body((Object) csv.getBody());
                    }
                    return ResponseEntity.ok()
                            .contentType(MediaType.APPLICATION_JSON)
                            .body((Object) data);
                })
                .onErrorResume(e -> {
                    log.error("Error proxying {}: {}", collection, e.getMessage());
                    return Mono.just(ResponseEntity.internalServerError()
                            .body((Object) Map.of("error", e.getMessage())));
                });
    }
}
