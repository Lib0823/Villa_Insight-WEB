package com.villainsight.listing.analysis;

import java.util.List;

/** 6년 보유 시뮬레이션 결과. 금액 단위는 만 원. */
public record Simulation(
        long price, double acqTaxRate, long acqTax, String acqTaxReason, long brokerage, double ltvPercent, long loan,
        String loanNote, double interestRate, long cashNeeded, Double dsrPercent, long rentDeposit, long monthlyRent,
        double rentalYieldPercent, double annualAppreciation, long salePrice, long saleCosts, long capitalGain,
        boolean exemptionEligible, long capitalGainsTax, long netProfit, double totalReturnPercent,
        List<Step> schedule, List<YearRow> years, List<String> warnings,
        boolean gapMode, long annualPropertyTax, long totalHoldingTax, String capitalGainsBasis,
        double annualizedReturnPercent) {

    /** 일정 한 단계. month 는 매수 시점부터의 개월. */
    public record Step(int month, String label, String detail) {
    }

    public record YearRow(int year, String phase, long interest, long rentIncome, long holdingTax, long net,
                          boolean warning) {
    }
}
