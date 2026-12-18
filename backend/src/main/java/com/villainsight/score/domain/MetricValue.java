package com.villainsight.score.domain;

/** 한 동의 한 항목 원값. sampleSize 는 표본 수(실거래 기반 항목만). */
public record MetricValue(Double raw, Integer sampleSize) {

    public static MetricValue of(Double raw, Integer sampleSize) {
        return new MetricValue(raw, sampleSize);
    }

    public boolean usable(Metric metric) {
        if (raw == null || raw.isNaN() || raw.isInfinite()) {
            return false;
        }
        return !metric.tradeBased() || (sampleSize != null && sampleSize >= Metric.MIN_SAMPLE);
    }
}
