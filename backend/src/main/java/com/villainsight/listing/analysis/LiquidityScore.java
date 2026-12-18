package com.villainsight.listing.analysis;

import java.util.List;

/** 팔기 쉬운 정도(20점). parts 는 항목별 점수 설명. */
public record LiquidityScore(double points, List<Part> parts) {

    public record Part(String label, double points, double max, String detail) {
    }

    public String summary() {
        return parts.stream().filter(p -> p.points() < p.max() * 0.5).map(Part::label).reduce((a, b) -> a + "·" + b)
                .map(s -> s + " 약함").orElse("고르게 양호");
    }
}
