package com.openf1.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pure-unit tests for CsvService — no Spring context required.
 *
 * Strategy:
 *  - Verify HTTP headers (Content-Type, Content-Disposition, Content-Length) are correct.
 *  - Verify header row is derived from the first row's key set.
 *  - Verify data rows are ordered to match the header.
 *  - Verify CSV escaping: commas, double-quotes, and newlines inside field values.
 *  - Verify null field values render as empty strings.
 *  - Verify empty data list produces an empty body with a 200 OK response.
 *  - Verify the collection name ends up in the Content-Disposition filename.
 */
class CsvServiceTest {

    private CsvService csvService;

    @BeforeEach
    void setUp() {
        csvService = new CsvService();
    }

    // -------------------------------------------------------------------------
    // HTTP response structure
    // -------------------------------------------------------------------------

    @Test
    void shouldReturn200OkStatus() {
        List<Map<String, Object>> data = List.of(Map.of("col", "val"));
        ResponseEntity<byte[]> response = csvService.toCsvResponse(data, "laps");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void shouldSetContentTypeToTextCsvWithUtf8Charset() {
        List<Map<String, Object>> data = List.of(Map.of("col", "val"));
        ResponseEntity<byte[]> response = csvService.toCsvResponse(data, "laps");

        String contentType = response.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE);
        assertThat(contentType).isNotNull();
        assertThat(contentType).startsWith("text/csv");
        assertThat(contentType).containsIgnoringCase("utf-8");
    }

    @Test
    void shouldSetContentDispositionWithCollectionNameAsFilename() {
        List<Map<String, Object>> data = List.of(Map.of("col", "val"));
        ResponseEntity<byte[]> response = csvService.toCsvResponse(data, "car_data");

        String disposition = response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertThat(disposition).isNotNull();
        assertThat(disposition).contains("attachment");
        assertThat(disposition).contains("car_data.csv");
    }

    @Test
    void shouldSetContentLengthMatchingActualBodyLength() {
        List<Map<String, Object>> data = List.of(Map.of("speed", "320"));
        ResponseEntity<byte[]> response = csvService.toCsvResponse(data, "car_data");

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getHeaders().getContentLength())
                .isEqualTo(response.getBody().length);
    }

    // -------------------------------------------------------------------------
    // CSV structure — header and data rows
    // -------------------------------------------------------------------------

    @Test
    void shouldWriteHeaderRowFromFirstRowKeySet() {
        // Use LinkedHashMap to guarantee key order
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("driver_number", 44);
        row.put("lap_number", 12);
        row.put("lap_duration", 90.123);

        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(row), "laps");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\r?\n");

        assertThat(lines[0]).isEqualTo("driver_number,lap_number,lap_duration");
    }

    @Test
    void shouldWriteDataRowWithValuesMatchingHeaderOrder() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("driver_number", 44);
        row.put("lap_number", 12);
        row.put("lap_duration", 90.5);

        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(row), "laps");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\r?\n");

        assertThat(lines).hasSizeGreaterThanOrEqualTo(2);
        assertThat(lines[1]).isEqualTo("44,12,90.5");
    }

    @Test
    void shouldWriteMultipleDataRows() {
        List<Map<String, Object>> data = new ArrayList<>();
        for (int lap = 1; lap <= 3; lap++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("lap_number", lap);
            data.add(row);
        }

        ResponseEntity<byte[]> response = csvService.toCsvResponse(data, "laps");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\r?\n");

        // 1 header + 3 data rows
        assertThat(lines).hasSizeGreaterThanOrEqualTo(4);
        assertThat(lines[1]).isEqualTo("1");
        assertThat(lines[2]).isEqualTo("2");
        assertThat(lines[3]).isEqualTo("3");
    }

    // -------------------------------------------------------------------------
    // CSV escaping
    // -------------------------------------------------------------------------

    @Test
    void shouldQuoteFieldContainingComma() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("team_name", "Red Bull, Racing");

        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(row), "drivers");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\r?\n");

        assertThat(lines[1]).isEqualTo("\"Red Bull, Racing\"");
    }

    @Test
    void shouldQuoteFieldContainingDoubleQuoteAndDoubleEscapeIt() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("message", "He said \"go faster\"");

        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(row), "race_control");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\r?\n");

        assertThat(lines[1]).isEqualTo("\"He said \"\"go faster\"\"\"");
    }

    @Test
    void shouldQuoteFieldContainingNewline() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("notes", "line1\nline2");

        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(row), "race_control");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);

        // The entire CSV body should contain the quoted field
        assertThat(csv).contains("\"line1\nline2\"");
    }

    @Test
    void shouldNotQuotePlainAlphanumericField() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("status", "ACTIVE");

        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(row), "drivers");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\r?\n");

        assertThat(lines[1]).isEqualTo("ACTIVE");
    }

    // -------------------------------------------------------------------------
    // Null values
    // -------------------------------------------------------------------------

    @Test
    void shouldRenderNullValueAsEmptyString() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("driver_number", 44);
        row.put("sector_1_time", null);
        row.put("lap_number", 5);

        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(row), "laps");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\r?\n");

        assertThat(lines[1]).isEqualTo("44,,5");
    }

    @Test
    void shouldRenderAllNullValuesAsEmptyStrings() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("a", null);
        row.put("b", null);

        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(row), "test");
        String csv = new String(response.getBody(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\r?\n");

        assertThat(lines[1]).isEqualTo(",");
    }

    // -------------------------------------------------------------------------
    // Empty data
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnEmptyBodyWhenDataListIsEmpty() {
        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(), "laps");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull().isEmpty();
    }

    @Test
    void shouldReturnEmptyBodyWhenDataIsNull() {
        ResponseEntity<byte[]> response = csvService.toCsvResponse(null, "laps");

        assertThat(response.getBody()).isNotNull().isEmpty();
    }

    @Test
    void shouldSetZeroContentLengthForEmptyData() {
        ResponseEntity<byte[]> response = csvService.toCsvResponse(List.of(), "laps");
        assertThat(response.getHeaders().getContentLength()).isZero();
    }
}
