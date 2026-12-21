package com.villainsight.rule.application;

import org.springframework.stereotype.Component;

/**
 * 보유세·양도세 근사 계산. 금액 단위는 만 원. 세법 개정과 감면 조합을 모두 반영하지 않는 추정치다.
 * <ul>
 *   <li>재산세(주택): 공시가 × 공정시장가액비율(1주택 공시가 3억 이하 43%, 6억 이하 44%, 그 외 45%, 다주택 60%)
 *   → 누진세율(1주택 9억 이하는 특례세율), 지방교육세 20%, 도시지역분 0.14%.</li>
 *   <li>종합부동산세: 공시가 합계가 기본공제(1주택 12억, 그 외 9억)를 넘으면 경고만 하고 계산하지 않는다.</li>
 *   <li>양도세: 기본공제 250만 원, 장기보유특별공제(3년 이상 연 2%, 1세대1주택은 보유 4%·거주 4%),
 *   1세대1주택 12억 초과분 안분, 누진세율 6~45%, 지방소득세 10%.
 *   1세대1주택 공제(보유 4%·거주 4%)는 거주 2년 이상일 때만, 못 채우면 일반 공제(연 2%)를 쓴다.
 *   조정대상지역 다주택 중과(2026-05-10 재개): 2주택 +20%p, 3주택 이상 +30%p, 장기보유공제 배제.</li>
 * </ul>
 */
@Component
public class HoldingTaxCalculator {

    static final long ONE_HOUSE_SPECIAL_LIMIT = 90_000;
    static final long HIGH_PRICE_LINE = 120_000;
    static final long BASIC_DEDUCTION = 250;

    /** 연 재산세(+지방교육세, 도시지역분). officialPrice 는 이 집 공시가. */
    public long propertyTax(long officialPrice, boolean oneHouse) {
        if (officialPrice <= 0) {
            return 0;
        }
        double ratio = !oneHouse ? 0.60 : officialPrice <= 30_000 ? 0.43 : officialPrice <= 60_000 ? 0.44 : 0.45;
        double base = officialPrice * ratio;
        boolean special = oneHouse && officialPrice <= ONE_HOUSE_SPECIAL_LIMIT;
        double tax;
        if (special) {
            tax = base <= 6_000 ? base * 0.0005
                    : base <= 15_000 ? 3 + (base - 6_000) * 0.001
                    : base <= 30_000 ? 12 + (base - 15_000) * 0.002
                    : 42 + (base - 30_000) * 0.0035;
        } else {
            tax = base <= 6_000 ? base * 0.001
                    : base <= 15_000 ? 6 + (base - 6_000) * 0.0015
                    : base <= 30_000 ? 19.5 + (base - 15_000) * 0.0025
                    : 57 + (base - 30_000) * 0.004;
        }
        double education = tax * 0.2;
        double urban = base * 0.0014;
        return Math.round(tax + education + urban);
    }

    /** 종부세 대상 가능성(이 집 공시가만으로 본다). */
    public boolean comprehensiveTaxLikely(long officialPrice, boolean oneHouse) {
        return officialPrice > (oneHouse ? 120_000 : 90_000);
    }

    public record CapitalGainsTax(long taxableGain, double longTermDeductionPercent, long tax, String basis) {
    }

    /**
     * @param gain        양도차익(필요경비 뺀 값)
     * @param salePrice   양도가
     * @param holdYears   보유 연수
     * @param liveYears   거주 연수
     * @param oneHouseExempt 1세대1주택 비과세 요건 충족 여부(12억 초과분만 과세)
     */
    public CapitalGainsTax capitalGains(long gain, long salePrice, int holdYears, int liveYears, boolean oneHouseExempt) {
        return capitalGains(gain, salePrice, holdYears, liveYears, oneHouseExempt, 0);
    }

    /**
     * @param heavyHouses 조정대상지역 주택을 팔 때 세대 보유 주택 수(2 이상이면 중과). 중과가 아니면 0.
     */
    public CapitalGainsTax capitalGains(long gain, long salePrice, int holdYears, int liveYears, boolean oneHouseExempt,
                                        int heavyHouses) {
        if (gain <= 0) {
            return new CapitalGainsTax(0, 0, 0, "양도차익 없음");
        }
        long taxable = gain;
        double ltdPercent;
        String basis;
        if (oneHouseExempt) {
            if (salePrice <= HIGH_PRICE_LINE) {
                return new CapitalGainsTax(0, 0, 0, "1세대1주택 비과세(양도가 12억 이하)");
            }
            taxable = Math.round(gain * (salePrice - HIGH_PRICE_LINE) / (double) salePrice);
            if (holdYears < 3) {
                ltdPercent = 0;
            } else if (liveYears < 2) {
                // 표2(보유 4%+거주 4%)는 2년 이상 거주가 조건이다. 거주를 못 채우면 표1(연 2%)로 공제한다.
                ltdPercent = Math.min(30, holdYears * 2);
            } else {
                ltdPercent = Math.min(40, holdYears * 4) + Math.min(40, liveYears * 4);
            }
            basis = "1세대1주택 12억 초과분 과세, 장기보유공제 " + (int) ltdPercent + "%";
        } else if (heavyHouses >= 2) {
            ltdPercent = 0;
            basis = "조정대상지역 " + (heavyHouses >= 3 ? "3주택 이상 중과 +30%p" : "2주택 중과 +20%p")
                    + ", 장기보유공제 배제";
        } else {
            ltdPercent = holdYears < 3 ? 0 : Math.min(30, holdYears * 2);
            basis = "일반 과세, 장기보유공제 " + (int) ltdPercent + "%";
        }
        long afterLtd = Math.round(taxable * (1 - ltdPercent / 100.0));
        long base = Math.max(0, afterLtd - BASIC_DEDUCTION);
        double surcharge = oneHouseExempt ? 0 : heavyHouses >= 3 ? 0.30 : heavyHouses == 2 ? 0.20 : 0;
        long tax = Math.round((progressive(base) + base * surcharge) * 1.1);
        return new CapitalGainsTax(base, ltdPercent, tax, basis + ", 기본공제 250만, 지방소득세 포함");
    }

    /** 종합소득세율 누진 구조(만 원). */
    static double progressive(long base) {
        long[] limits = {1_400, 5_000, 8_800, 15_000, 30_000, 50_000, 100_000};
        double[] rates = {0.06, 0.15, 0.24, 0.35, 0.38, 0.40, 0.42};
        long[] deductions = {0, 126, 576, 1_544, 1_994, 2_594, 3_594};
        for (int i = 0; i < limits.length; i++) {
            if (base <= limits[i]) {
                return base * rates[i] - deductions[i];
            }
        }
        return base * 0.45 - 6_594;
    }
}
