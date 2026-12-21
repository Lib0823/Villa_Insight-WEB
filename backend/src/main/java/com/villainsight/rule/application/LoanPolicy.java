package com.villainsight.rule.application;

import org.springframework.stereotype.Component;

/**
 * 주택담보대출 LTV·한도·DSR (10·15 대책 기준 단순화). 금액 단위는 만 원.
 */
@Component
public class LoanPolicy {

    public static final double DSR_LIMIT = 40.0;
    private static final long REGULATED_LIMIT = 60_000;
    private static final long REGULATED_LIMIT_PRICE_CAP = 150_000;
    private static final long REGULATED_MID_LIMIT = 40_000;
    private static final long REGULATED_MID_PRICE_CAP = 250_000;
    private static final long REGULATED_HIGH_LIMIT = 20_000;

    public record LoanTerms(double ltvPercent, long maxLoan, String note) {
    }

    public LoanTerms terms(long price, boolean adjusted, int existingHouses, boolean firstTimeBuyer) {
        double ltv;
        String note;
        if (adjusted) {
            if (existingHouses >= 2) {
                return new LoanTerms(0, 0, "규제지역 2주택 이상은 주택구입 주담대 불가");
            }
            if (existingHouses == 1) {
                ltv = 40;
                note = "1주택자는 기존 주택 처분 조건부(6개월 안)로만 가능";
            } else {
                ltv = firstTimeBuyer ? 70 : 40;
                note = firstTimeBuyer ? "규제지역 생애최초 LTV 70%" : "규제지역 무주택 LTV 40%";
            }
            // 10·15 대책: 시가 15억 이하 6억, 15~25억 4억, 25억 초과 2억
            long limit = price <= REGULATED_LIMIT_PRICE_CAP ? REGULATED_LIMIT
                    : price <= REGULATED_MID_PRICE_CAP ? REGULATED_MID_LIMIT : REGULATED_HIGH_LIMIT;
            long loan = Math.min(Math.round(price * ltv / 100.0), limit);
            return new LoanTerms(ltv, loan, note + ", 한도 " + limit / 10_000 + "억, 6개월 안 전입");
        }
        ltv = existingHouses == 0 ? (firstTimeBuyer ? 80 : 70) : 60;
        note = existingHouses == 0 ? "비규제지역 무주택 LTV " + (int) ltv + "%" : "비규제지역 유주택 LTV 60%";
        return new LoanTerms(ltv, Math.round(price * ltv / 100.0), note);
    }

    /** 원리금 균등 30년, 스트레스 금리 가산 후 연 상환액(만 원). */
    public long annualPayment(long loan, double ratePercent, boolean adjusted) {
        if (loan <= 0) {
            return 0;
        }
        double stressed = ratePercent + (adjusted ? 3.0 : 1.5);
        double r = stressed / 100 / 12;
        int n = 360;
        double monthly = loan * r * Math.pow(1 + r, n) / (Math.pow(1 + r, n) - 1);
        return Math.round(monthly * 12);
    }
}
