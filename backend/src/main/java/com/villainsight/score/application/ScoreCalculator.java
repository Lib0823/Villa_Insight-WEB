package com.villainsight.score.application;

import com.villainsight.common.util.Stats;
import com.villainsight.score.domain.Metric;
import com.villainsight.score.domain.MetricGroup;
import com.villainsight.score.domain.MetricValue;
import com.villainsight.score.domain.Penalty;
import com.villainsight.score.domain.ScoreCard;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 동 점수 계산(순수 함수). 가중치 없이:
 * 1) 항목별로 같은 시·도 안 백분위(0~100), 낮을수록 좋은 항목은 100에서 뺀다.
 * 2) 표본 부족·데이터 없는 항목은 그 동의 나머지 항목 평균으로 채워 합산한다.
 * 3) 합산(최대 1100) − 감점.
 */
@Component
public class ScoreCalculator {

    public List<ScoreCard> calculate(Map<String, String> sidoByAdm,
                                     Map<Metric, Map<String, MetricValue>> values,
                                     Map<String, List<Penalty>> penalties) {
        Map<Metric, Map<String, Double>> itemScores = new EnumMap<>(Metric.class);
        for (Metric metric : Metric.values()) {
            itemScores.put(metric, percentileScores(metric, sidoByAdm, values.getOrDefault(metric, Map.of())));
        }
        List<ScoreCard> cards = new ArrayList<>();
        for (String admCd : sidoByAdm.keySet()) {
            Map<Metric, Double> own = new EnumMap<>(Metric.class);
            for (Metric metric : Metric.values()) {
                Double s = itemScores.get(metric).get(admCd);
                if (s != null) {
                    own.put(metric, Stats.round1(s));
                }
            }
            if (own.isEmpty()) {
                continue;
            }
            double fill = own.values().stream().mapToDouble(Double::doubleValue).average().orElse(0);
            Map<MetricGroup, Double> groups = new EnumMap<>(MetricGroup.class);
            double sum = 0;
            for (Metric metric : Metric.values()) {
                double s = own.getOrDefault(metric, fill);
                groups.merge(metric.group(), s, Double::sum);
                sum += s;
            }
            groups.replaceAll((g, v) -> Stats.round1(v));
            List<Penalty> ps = penalties.getOrDefault(admCd, List.of());
            double total = sum - ps.stream().mapToDouble(Penalty::points).sum();
            cards.add(new ScoreCard(admCd, own, groups, Stats.round1(total), ps));
        }
        return cards;
    }

    private Map<String, Double> percentileScores(Metric metric, Map<String, String> sidoByAdm,
                                                 Map<String, MetricValue> metricValues) {
        Map<String, Map<String, Double>> bySido = new HashMap<>();
        metricValues.forEach((admCd, v) -> {
            String sido = sidoByAdm.get(admCd);
            if (sido != null && v.usable(metric)) {
                bySido.computeIfAbsent(sido, k -> new HashMap<>()).put(admCd, v.raw());
            }
        });
        Map<String, Double> result = new HashMap<>();
        bySido.values().forEach(group -> {
            List<Double> sorted = group.values().stream().sorted().collect(Collectors.toList());
            group.forEach((admCd, raw) -> {
                double pct = Stats.percentileRank(raw, sorted);
                result.put(admCd, metric.higherIsBetter() ? pct : 100 - pct);
            });
        });
        return result;
    }
}
