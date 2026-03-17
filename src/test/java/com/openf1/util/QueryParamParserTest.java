package com.openf1.util;

import com.openf1.model.ComparisonOperator;
import com.openf1.model.QueryParam;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pure-unit tests for QueryParamParser — no Spring context required.
 *
 * Strategy:
 *  - Verify every operator suffix (>=, <=, >, <, none → EQ) is recognised.
 *  - Verify multi-value params each produce a separate QueryParam.
 *  - Verify hasLatestValue correctly identifies "latest" only on EQ params.
 *  - Edge cases: empty map, empty value list, empty string value.
 */
class QueryParamParserTest {

    // -------------------------------------------------------------------------
    // parse() — operator detection
    // -------------------------------------------------------------------------

    @Test
    void shouldParseEqualityOperatorWhenNoSuffixPresent() {
        // Arrange
        Map<String, List<String>> params = Map.of("driver_number", List.of("44"));

        // Act
        List<QueryParam> result = QueryParamParser.parse(params);

        // Assert
        assertThat(result).hasSize(1);
        QueryParam qp = result.get(0);
        assertThat(qp.field()).isEqualTo("driver_number");
        assertThat(qp.operator()).isEqualTo(ComparisonOperator.EQ);
        assertThat(qp.value()).isEqualTo("44");
    }

    @Test
    void shouldParseGteOperatorWhenKeyEndsWithGreaterThanEquals() {
        Map<String, List<String>> params = Map.of("lap_number>=", List.of("5"));

        List<QueryParam> result = QueryParamParser.parse(params);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).field()).isEqualTo("lap_number");
        assertThat(result.get(0).operator()).isEqualTo(ComparisonOperator.GTE);
        assertThat(result.get(0).value()).isEqualTo("5");
    }

    @Test
    void shouldParseLteOperatorWhenKeyEndsWithLessThanEquals() {
        Map<String, List<String>> params = Map.of("speed<=", List.of("320"));

        List<QueryParam> result = QueryParamParser.parse(params);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).field()).isEqualTo("speed");
        assertThat(result.get(0).operator()).isEqualTo(ComparisonOperator.LTE);
    }

    @Test
    void shouldParseGtOperatorWhenKeyEndsWithGreaterThan() {
        Map<String, List<String>> params = Map.of("rpm>", List.of("8000"));

        List<QueryParam> result = QueryParamParser.parse(params);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).field()).isEqualTo("rpm");
        assertThat(result.get(0).operator()).isEqualTo(ComparisonOperator.GT);
    }

    @Test
    void shouldParseLtOperatorWhenKeyEndsWithLessThan() {
        Map<String, List<String>> params = Map.of("throttle<", List.of("50"));

        List<QueryParam> result = QueryParamParser.parse(params);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).field()).isEqualTo("throttle");
        assertThat(result.get(0).operator()).isEqualTo(ComparisonOperator.LT);
    }

    /**
     * GTE must win over GT when key ends with ">=": the longer suffix is checked first in
     * the implementation, so "speed>=" must not be treated as GT with trailing "=".
     */
    @Test
    void shouldPreferGteOverGtWhenKeyEndsWithGreaterThanEquals() {
        Map<String, List<String>> params = Map.of("speed>=", List.of("200"));

        List<QueryParam> result = QueryParamParser.parse(params);

        assertThat(result.get(0).operator()).isEqualTo(ComparisonOperator.GTE);
        assertThat(result.get(0).field()).isEqualTo("speed");
    }

    // -------------------------------------------------------------------------
    // parse() — multi-value and structural behaviour
    // -------------------------------------------------------------------------

    @Test
    void shouldProduceOneQueryParamPerValueWhenMultipleValuesForSameKey() {
        // Arrange — two driver numbers passed for the same key
        Map<String, List<String>> params = Map.of("driver_number", List.of("1", "44", "16"));

        // Act
        List<QueryParam> result = QueryParamParser.parse(params);

        // Assert
        assertThat(result).hasSize(3);
        assertThat(result).extracting(QueryParam::field).containsOnly("driver_number");
        assertThat(result).extracting(QueryParam::operator).containsOnly(ComparisonOperator.EQ);
        assertThat(result).extracting(QueryParam::value).containsExactlyInAnyOrder("1", "44", "16");
    }

    @Test
    void shouldParseMultipleDistinctKeysIntoSeparateQueryParams() {
        Map<String, List<String>> params = Map.of(
                "session_key", List.of("9158"),
                "driver_number", List.of("44")
        );

        List<QueryParam> result = QueryParamParser.parse(params);

        assertThat(result).hasSize(2);
        assertThat(result).extracting(QueryParam::field)
                .containsExactlyInAnyOrder("session_key", "driver_number");
    }

    @Test
    void shouldReturnEmptyListWhenParamsMapIsEmpty() {
        List<QueryParam> result = QueryParamParser.parse(Map.of());

        assertThat(result).isEmpty();
    }

    @Test
    void shouldHandleEmptyStringValueWithoutThrowing() {
        Map<String, List<String>> params = Map.of("session_key", List.of(""));

        List<QueryParam> result = QueryParamParser.parse(params);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).value()).isEmpty();
        assertThat(result.get(0).operator()).isEqualTo(ComparisonOperator.EQ);
    }

    // -------------------------------------------------------------------------
    // hasLatestValue()
    // -------------------------------------------------------------------------

    @Test
    void shouldReturnTrueWhenSessionKeyHasLatestValueCaseInsensitive() {
        List<QueryParam> params = List.of(
                new QueryParam("session_key", ComparisonOperator.EQ, "latest")
        );

        assertThat(QueryParamParser.hasLatestValue(params, "session_key")).isTrue();
    }

    @Test
    void shouldReturnTrueWhenLatestIsUpperCased() {
        List<QueryParam> params = List.of(
                new QueryParam("session_key", ComparisonOperator.EQ, "LATEST")
        );

        assertThat(QueryParamParser.hasLatestValue(params, "session_key")).isTrue();
    }

    @Test
    void shouldReturnTrueWhenLatestIsMixedCase() {
        List<QueryParam> params = List.of(
                new QueryParam("meeting_key", ComparisonOperator.EQ, "Latest")
        );

        assertThat(QueryParamParser.hasLatestValue(params, "meeting_key")).isTrue();
    }

    @Test
    void shouldReturnFalseWhenFieldMatchesButOperatorIsNotEq() {
        // "session_key>=" with value "latest" is unusual but should NOT trigger resolution
        List<QueryParam> params = List.of(
                new QueryParam("session_key", ComparisonOperator.GTE, "latest")
        );

        assertThat(QueryParamParser.hasLatestValue(params, "session_key")).isFalse();
    }

    @Test
    void shouldReturnFalseWhenFieldDoesNotMatch() {
        List<QueryParam> params = List.of(
                new QueryParam("driver_number", ComparisonOperator.EQ, "latest")
        );

        assertThat(QueryParamParser.hasLatestValue(params, "session_key")).isFalse();
    }

    @Test
    void shouldReturnFalseWhenValueIsNotLatest() {
        List<QueryParam> params = List.of(
                new QueryParam("session_key", ComparisonOperator.EQ, "9158")
        );

        assertThat(QueryParamParser.hasLatestValue(params, "session_key")).isFalse();
    }

    @Test
    void shouldReturnFalseWhenParamListIsEmpty() {
        assertThat(QueryParamParser.hasLatestValue(List.of(), "session_key")).isFalse();
    }

    // -------------------------------------------------------------------------
    // Operator symbol sanity check
    // -------------------------------------------------------------------------

    @ParameterizedTest(name = "{0} has symbol {1}")
    @CsvSource({
            "EQ,  =",
            "GTE, >=",
            "LTE, <=",
            "GT,  >",
            "LT,  <"
    })
    void shouldHaveCorrectSymbolForEachOperator(String operatorName, String expectedSymbol) {
        ComparisonOperator op = ComparisonOperator.valueOf(operatorName.trim());
        assertThat(op.getSymbol()).isEqualTo(expectedSymbol.trim());
    }
}
