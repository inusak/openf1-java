package com.openf1.model;

public record QueryParam(String field, ComparisonOperator operator, String value) {
}
