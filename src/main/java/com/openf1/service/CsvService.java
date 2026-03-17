package com.openf1.service;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

@Service
public class CsvService {

    private static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    public ResponseEntity<byte[]> toCsvResponse(List<Map<String, Object>> data, String collection) {
        byte[] csv = serialize(data);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(TEXT_CSV);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(collection + ".csv").build());
        headers.setContentLength(csv.length);

        return ResponseEntity.ok().headers(headers).body(csv);
    }

    private byte[] serialize(List<Map<String, Object>> data) {
        if (data == null || data.isEmpty()) {
            return new byte[0];
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(baos, StandardCharsets.UTF_8))) {
            // Header row
            List<String> keys = List.copyOf(data.get(0).keySet());
            writer.println(joinCsv(keys));

            // Data rows
            for (Map<String, Object> row : data) {
                StringJoiner joiner = new StringJoiner(",");
                for (String key : keys) {
                    Object val = row.get(key);
                    joiner.add(escapeField(val));
                }
                writer.println(joiner);
            }
        }
        return baos.toByteArray();
    }

    private String joinCsv(List<String> fields) {
        StringJoiner joiner = new StringJoiner(",");
        fields.forEach(joiner::add);
        return joiner.toString();
    }

    private String escapeField(Object value) {
        if (value == null) {
            return "";
        }
        String str = value.toString();
        if (str.contains(",") || str.contains("\"") || str.contains("\n")) {
            return "\"" + str.replace("\"", "\"\"") + "\"";
        }
        return str;
    }
}
