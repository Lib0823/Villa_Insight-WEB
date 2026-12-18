package com.villainsight.rule.application;

import org.springframework.stereotype.Component;

/**
 * 취득세·중개보수 계산. 금액 단위는 만 원. 복잡한 감면 조합은 다루지 않고 '확인 필요'로 넘긴다.
 */
@Component
public class TaxCalculator {

    private static final long SIX_HUNDRED_MILLION = 60_000;
    private static final long NINE_HUNDRED_MILLION = 90_000;
    private static final long FIRST_TIME_LIMIT_PRICE = 120_000;
    private static final long FIRST_TIME_MAX_REDUCTION = 200;
    private static final double NATIONAL_HOUSING_AREA = 85.0;

    /**
     * @param ratePercent 취득세 + 지방교육세 + 농특세 합계 세율(%)
     * @param amount      납부 예상액(만 원, 생애최초 감면 반영)
     */
    public record AcquisitionTax(double ratePercent, long amount, long reduction, String reason, boolean heavy) {
    }

    public AcquisitionTax acquisition(long price, double area, int existingHouses, boolean adjusted,
                                      boolean temporaryTwoHouse, boolean firstTimeBuyer) {
        int after = existingHouses + 1;
        double heavyRate = heavyRate(after, adjusted, temporaryTwoHouse);
        double acquisitionRate;
        double educationRate;
        double ruralRate;
        String reason;
        if (heavyRate > 0) {
            acquisitionRate = heavyRate;
            educationRate = 0.4;
            ruralRate = area > NATIONAL_HOUSING_AREA ? (heavyRate == 8 ? 0.6 : 1.0) : 0;
            reason = (adjusted ? "조정대상지역 " : "비조정지역 ") + after + "주택 중과 " + (int) heavyRate + "%";
        } else {
            acquisitionRate = basicRate(price);
            educationRate = acquisitionRate * 0.1;
            ruralRate = area > NATIONAL_HOUSING_AREA ? 0.2 : 0;
            reason = (temporaryTwoHouse ? "일시적 2주택(3년 안 처분) 1주택 세율 " : after + "주택 기본세율 ")
                    + String.format("%.2f", acquisitionRate) + "%";
        }
        double total = acquisitionRate + educationRate + ruralRate;
        long gross = Math.round(price * total / 100.0);
        long reduction = 0;
        if (firstTimeBuyer && heavyRate == 0 && price <= FIRST_TIME_LIMIT_PRICE) {
            reduction = Math.min(FIRST_TIME_MAX_REDUCTION, Math.round(price * acquisitionRate / 100.0));
            reason += ", 생애최초 감면 최대 200만 원";
        }
        if (area <= NATIONAL_HOUSING_AREA) {
            reason += ", 85㎡ 이하 농특세 없음";
        }
        return new AcquisitionTax(Math.round(total * 100) / 100.0, gross - reduction, reduction, reason, heavyRate > 0);
    }

    /** 주택 유상취득 기본세율(%). 6~9억은 (가격 × 2/3억 − 3)%. */
    static double basicRate(long price) {
        if (price <= SIX_HUNDRED_MILLION) {
            return 1.0;
        }
        if (price <= NINE_HUNDRED_MILLION) {
            double rate = price / 10_000.0 * 2 / 3 - 3;
            return Math.round(rate * 100) / 100.0;
        }
        return 3.0;
    }

    private static double heavyRate(int housesAfter, boolean adjusted, boolean temporaryTwoHouse) {
        if (adjusted) {
            if (housesAfter == 2) {
                return temporaryTwoHouse ? 0 : 8;
            }
            return housesAfter >= 3 ? 12 : 0;
        }
        if (housesAfter == 3) {
            return 8;
        }
        return housesAfter >= 4 ? 12 : 0;
    }

    /** 매매 중개보수 상한(만 원). */
    public long brokerageFee(long price) {
        double rate;
        Long cap = null;
        if (price < 5_000) {
            rate = 0.6;
            cap = 25L;
        } else if (price < 20_000) {
            rate = 0.5;
            cap = 80L;
        } else if (price < 90_000) {
            rate = 0.4;
        } else if (price < 120_000) {
            rate = 0.5;
        } else if (price < 150_000) {
            rate = 0.6;
        } else {
            rate = 0.7;
        }
        long fee = Math.round(price * rate / 100.0);
        return cap == null ? fee : Math.min(fee, cap);
    }
}
