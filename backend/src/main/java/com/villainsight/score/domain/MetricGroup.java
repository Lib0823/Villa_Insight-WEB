package com.villainsight.score.domain;

public enum MetricGroup {
    PRICE("가격"),
    RENTAL("임대 수요"),
    LOCATION("입지"),
    SUPPLY("공급·환금성");

    private final String label;

    MetricGroup(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
