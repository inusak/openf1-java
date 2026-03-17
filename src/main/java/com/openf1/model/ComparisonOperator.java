package com.openf1.model;

public enum ComparisonOperator {
    EQ("="),
    GTE(">="),
    LTE("<="),
    GT(">"),
    LT("<");

    private final String symbol;

    ComparisonOperator(String symbol) {
        this.symbol = symbol;
    }

    public String getSymbol() {
        return symbol;
    }
}
