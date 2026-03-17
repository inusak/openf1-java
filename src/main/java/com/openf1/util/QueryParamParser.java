package com.openf1.util;

import com.openf1.model.ComparisonOperator;
import com.openf1.model.QueryParam;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Parses raw query parameters into typed QueryParam records.
 * Handles operators encoded in the param name (e.g. "speed>=200") or in the value.
 */
public class QueryParamParser {

    private QueryParamParser() {}

    /**
     * Parse a MultiValueMap of raw query params (from the HTTP request) into QueryParam list.
     * The Spring WebFlux controller will have already URL-decoded the params.
     */
    public static List<QueryParam> parse(Map<String, List<String>> params) {
        List<QueryParam> result = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : params.entrySet()) {
            String rawKey = entry.getKey();
            for (String rawValue : entry.getValue()) {
                result.add(parseOne(rawKey, rawValue));
            }
        }
        return result;
    }

    private static QueryParam parseOne(String key, String value) {
        // Operators embedded in the key, e.g. "lap_number>=" -> field="lap_number", op=GTE
        if (key.endsWith(">=")) {
            return new QueryParam(key.substring(0, key.length() - 2), ComparisonOperator.GTE, value);
        } else if (key.endsWith("<=")) {
            return new QueryParam(key.substring(0, key.length() - 2), ComparisonOperator.LTE, value);
        } else if (key.endsWith(">")) {
            return new QueryParam(key.substring(0, key.length() - 1), ComparisonOperator.GT, value);
        } else if (key.endsWith("<")) {
            return new QueryParam(key.substring(0, key.length() - 1), ComparisonOperator.LT, value);
        } else {
            return new QueryParam(key, ComparisonOperator.EQ, value);
        }
    }

    /**
     * Check if a given field has the value "latest" in the param list.
     */
    public static boolean hasLatestValue(List<QueryParam> params, String field) {
        return params.stream()
                .anyMatch(p -> p.field().equals(field)
                        && p.operator() == ComparisonOperator.EQ
                        && "latest".equalsIgnoreCase(p.value()));
    }
}
