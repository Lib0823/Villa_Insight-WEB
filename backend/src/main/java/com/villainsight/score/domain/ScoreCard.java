package com.villainsight.score.domain;

import java.util.List;
import java.util.Map;

/** 한 동의 계산된 점수. itemScores 에 없는 항목은 '표본 부족' 또는 '데이터 없음'. */
public record ScoreCard(
        String admCd,
        Map<Metric, Double> itemScores,
        Map<MetricGroup, Double> groupScores,
        double total,
        List<Penalty> penalties) {

    public double penaltyPoints() {
        return penalties.stream().mapToDouble(Penalty::points).sum();
    }
}
