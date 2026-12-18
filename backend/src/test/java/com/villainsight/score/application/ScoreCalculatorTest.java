package com.villainsight.score.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.villainsight.score.domain.Metric;
import com.villainsight.score.domain.MetricValue;
import com.villainsight.score.domain.Penalty;
import com.villainsight.score.domain.ScoreCard;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ScoreCalculatorTest {

    private final ScoreCalculator calculator = new ScoreCalculator();
    private final Map<String, String> sido = Map.of("A", "11", "B", "11", "C", "11");

    private Map<String, ScoreCard> byAdm(List<ScoreCard> cards) {
        return cards.stream().collect(Collectors.toMap(ScoreCard::admCd, Function.identity()));
    }

    @Test
    void lowerIsBetterMetricIsInverted() {
        var values = Map.of(Metric.PUBLIC_PRICE_RATIO, Map.of(
                "A", MetricValue.of(1.2, 30), "B", MetricValue.of(1.6, 30), "C", MetricValue.of(2.4, 30)));

        var cards = byAdm(calculator.calculate(sido, values, Map.of()));

        assertThat(cards.get("A").itemScores().get(Metric.PUBLIC_PRICE_RATIO)).isEqualTo(100.0);
        assertThat(cards.get("C").itemScores().get(Metric.PUBLIC_PRICE_RATIO)).isEqualTo(0.0);
    }

    @Test
    void smallSampleIsExcludedAndFilledWithOwnAverage() {
        var values = Map.of(
                Metric.PUBLIC_PRICE_RATIO, Map.of(
                        "A", MetricValue.of(1.2, 2), "B", MetricValue.of(1.6, 30), "C", MetricValue.of(2.4, 30)),
                Metric.BUS_ROUTES, Map.of(
                        "A", MetricValue.of(10.0, null), "B", MetricValue.of(5.0, null), "C", MetricValue.of(1.0, null)));

        var a = byAdm(calculator.calculate(sido, values, Map.of())).get("A");

        assertThat(a.itemScores()).doesNotContainKey(Metric.PUBLIC_PRICE_RATIO);
        assertThat(a.total()).isEqualTo(100.0 * Metric.values().length);
    }

    @Test
    void penaltiesAreSubtracted() {
        var values = Map.of(Metric.BUS_ROUTES, Map.of(
                "A", MetricValue.of(10.0, null), "B", MetricValue.of(5.0, null), "C", MetricValue.of(1.0, null)));

        var a = byAdm(calculator.calculate(sido, values, Map.of("A", List.of(Penalty.REDEVELOPMENT)))).get("A");

        assertThat(a.total()).isEqualTo(1100.0 - 110);
    }
}
