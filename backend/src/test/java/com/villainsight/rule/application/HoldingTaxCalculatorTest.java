package com.villainsight.rule.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HoldingTaxCalculatorTest {

    private final HoldingTaxCalculator calc = new HoldingTaxCalculator();

    @Test
    void 재산세_1주택_특례와_다주택() {
        // 공시가 2억, 1주택: 과표 8,600만 → 3 + 2,600×0.1% = 5.6, 교육세 1.12, 도시지역분 12.04
        assertThat(calc.propertyTax(20_000, true)).isEqualTo(19);
        // 다주택: 과표 1.2억 → 6 + 6,000×0.15% = 15, 교육세 3, 도시지역분 16.8
        assertThat(calc.propertyTax(20_000, false)).isEqualTo(35);
    }

    @Test
    void 누진세율() {
        assertThat(HoldingTaxCalculator.progressive(1_000)).isEqualTo(60.0);
        assertThat(HoldingTaxCalculator.progressive(6_000)).isEqualTo(6_000 * 0.24 - 576);
    }

    @Test
    void 일반과세_6년_보유는_장기보유공제_12퍼센트() {
        var r = calc.capitalGains(10_000, 40_000, 6, 0, false);
        assertThat(r.longTermDeductionPercent()).isEqualTo(12);
        assertThat(r.taxableGain()).isEqualTo(8_800 - 250);
        assertThat(r.tax()).isEqualTo(Math.round((8_550 * 0.24 - 576) * 1.1));
    }

    @Test
    void 비과세_12억_이하는_0원_초과분만_과세() {
        assertThat(calc.capitalGains(10_000, 110_000, 6, 2, true).tax()).isZero();
        var high = calc.capitalGains(30_000, 150_000, 6, 2, true);
        assertThat(high.tax()).isPositive();
        assertThat(high.longTermDeductionPercent()).isEqualTo(24 + 8);
    }
}
