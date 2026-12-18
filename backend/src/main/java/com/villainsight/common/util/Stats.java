package com.villainsight.common.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.OptionalDouble;

/** 중위값·백분위 같은 단순 통계. */
public final class Stats {

    private Stats() {
    }

    public static OptionalDouble median(Collection<? extends Number> values) {
        if (values == null || values.isEmpty()) {
            return OptionalDouble.empty();
        }
        List<Double> sorted = new ArrayList<>(values.size());
        values.forEach(v -> sorted.add(v.doubleValue()));
        Collections.sort(sorted);
        int n = sorted.size();
        double m = n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
        return OptionalDouble.of(m);
    }

    /**
     * value 가 population 안에서 차지하는 백분위(0~100). 같은 값은 평균 순위를 쓴다.
     */
    public static double percentileRank(double value, List<Double> sortedPopulation) {
        int n = sortedPopulation.size();
        if (n <= 1) {
            return 50.0;
        }
        int below = 0;
        int equal = 0;
        for (double v : sortedPopulation) {
            if (v < value) {
                below++;
            } else if (v == value) {
                equal++;
            }
        }
        double rank = below + Math.max(0, equal - 1) / 2.0;
        return rank / (n - 1) * 100.0;
    }

    public static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    public static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
