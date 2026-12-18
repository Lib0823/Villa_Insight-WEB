package com.villainsight.rule.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TaxCalculatorTest {

    private final TaxCalculator calculator = new TaxCalculator();

    @Test
    @DisplayName("6억 이하 무주택 85㎡ 이하: 취득세 1% + 지방교육세 0.1%")
    void basicRateUnderSixHundredMillion() {
        var tax = calculator.acquisition(30_000, 40, 0, false, false, false);

        assertThat(tax.ratePercent()).isEqualTo(1.1);
        assertThat(tax.amount()).isEqualTo(330);
        assertThat(tax.heavy()).isFalse();
    }

    @Test
    @DisplayName("6~9억 구간은 (가격 × 2/3억 − 3)% 로 계산한다")
    void progressiveRateBetweenSixAndNine() {
        assertThat(TaxCalculator.basicRate(75_000)).isEqualTo(2.0);
        assertThat(TaxCalculator.basicRate(90_001)).isEqualTo(3.0);
    }

    @Test
    @DisplayName("조정대상지역 2주택(일시적 2주택 아님)은 8% 중과")
    void heavyTaxInAdjustedArea() {
        var tax = calculator.acquisition(30_000, 40, 1, true, false, false);

        assertThat(tax.heavy()).isTrue();
        assertThat(tax.ratePercent()).isEqualTo(8.4);
    }

    @Test
    @DisplayName("일시적 2주택은 조정지역이어도 1주택 세율")
    void temporaryTwoHouseIsNotHeavy() {
        var tax = calculator.acquisition(30_000, 40, 1, true, true, false);

        assertThat(tax.heavy()).isFalse();
        assertThat(tax.ratePercent()).isEqualTo(1.1);
    }

    @Test
    @DisplayName("생애최초 감면은 최대 200만 원")
    void firstTimeBuyerReductionIsCapped() {
        var small = calculator.acquisition(15_000, 40, 0, false, false, true);
        var large = calculator.acquisition(50_000, 40, 0, false, false, true);

        assertThat(small.reduction()).isEqualTo(150);
        assertThat(large.reduction()).isEqualTo(200);
    }

    @Test
    @DisplayName("중개보수는 구간별 요율과 한도를 따른다")
    void brokerageFee() {
        assertThat(calculator.brokerageFee(4_000)).isEqualTo(24);
        assertThat(calculator.brokerageFee(19_000)).isEqualTo(80);
        assertThat(calculator.brokerageFee(30_000)).isEqualTo(120);
    }
}
