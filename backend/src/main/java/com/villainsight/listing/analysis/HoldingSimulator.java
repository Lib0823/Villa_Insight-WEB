package com.villainsight.listing.analysis;

import com.villainsight.rule.application.LoanPolicy;
import com.villainsight.rule.application.LoanPolicy.LoanTerms;
import com.villainsight.rule.application.TaxCalculator;
import com.villainsight.rule.application.TaxCalculator.AcquisitionTax;
import com.villainsight.rule.domain.UserProfile;
import com.villainsight.rule.domain.UserProfile.HoldPlan;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 6년 보유 시뮬레이션: 매수·전입(6개월 안) → 거주 → 임대 2년 + 갱신 2년(인상 5% 이내) → 임대 만기에 매도.
 * 세금·규제 탭의 내 조건을 그대로 쓰고 매수가·대출 조건만 바꿔 본다. 법률·세무 자문이 아니다.
 */
@Component
@RequiredArgsConstructor
public class HoldingSimulator {

    static final int HOLD_MONTHS = 72;
    static final double DEFAULT_INTEREST = 4.0;
    static final double DEFAULT_APPRECIATION = 2.0;
    static final long DEFAULT_RENT_DEPOSIT = 2_000;
    static final double RENEWAL_INCREASE = 0.05;
    static final long EXEMPTION_LIMIT = 120_000;
    static final double ROUGH_CGT_RATE = 0.24;

    private final TaxCalculator taxCalculator;
    private final LoanPolicy loanPolicy;

    public Simulation simulate(AnalysisInputs in, UserProfile profile, SimulationRequest req, double conversionRate) {
        long price = req.price() != null ? req.price() : in.askingPrice();
        boolean firstTime = profile.getFirstTimeBuyer() == UserProfile.FirstTimeBuyer.YES;
        int houses = profile.effectiveHouseCountAtPurchase();
        AcquisitionTax tax = taxCalculator.acquisition(price, in.area(), houses, in.adjustedArea(),
                profile.temporaryTwoHouse(), firstTime);
        long brokerage = taxCalculator.brokerageFee(price);
        LoanTerms policy = loanPolicy.terms(price, in.adjustedArea(), houses, firstTime);
        double ltv = req.ltvPercent() != null ? Math.min(req.ltvPercent(), policy.ltvPercent()) : policy.ltvPercent();
        long loan = Math.min(Math.round(price * ltv / 100.0), policy.maxLoan());
        double rate = req.interestRate() != null ? req.interestRate() : DEFAULT_INTEREST;
        long cashNeeded = price + tax.amount() + brokerage - loan;
        long annualInterest = Math.round(loan * rate / 100.0);
        Double dsr = profile.getAnnualIncome() == null || profile.getAnnualIncome() <= 0 ? null
                : loanPolicy.annualPayment(loan, rate, in.adjustedArea()) * 100.0 / profile.getAnnualIncome();

        long deposit = req.rentDeposit() != null ? req.rentDeposit() : DEFAULT_RENT_DEPOSIT;
        long monthly = req.monthlyRent() != null ? req.monthlyRent() : estimateMonthlyRent(in, deposit, conversionRate);

        HoldPlan plan = profile.getHoldPlan();
        int liveMonths = switch (plan) {
            case LIVE_2Y_THEN_RENT -> 24;
            case LIVE_ALWAYS -> HOLD_MONTHS;
            case RENT_NOW -> 0;
        };
        List<Simulation.Step> schedule = schedule(plan, liveMonths);
        List<Simulation.YearRow> years = new ArrayList<>();
        long totalRent = 0;
        long totalInterest = 0;
        List<String> warnings = new ArrayList<>();
        boolean firstTimeRentConflict = firstTime && liveMonths < 36;
        for (int year = 1; year <= 6; year++) {
            int startMonth = (year - 1) * 12;
            boolean renting = startMonth >= liveMonths;
            long rentForYear = 0;
            if (renting) {
                boolean renewed = startMonth >= liveMonths + 24;
                rentForYear = Math.round(monthly * 12 * (renewed ? 1 + RENEWAL_INCREASE : 1));
            }
            long interestForYear = renting ? Math.round(Math.max(0, loan - deposit) * rate / 100.0) : annualInterest;
            totalRent += rentForYear;
            totalInterest += interestForYear;
            boolean warn = renting && firstTimeRentConflict && startMonth < 36;
            years.add(new Simulation.YearRow(year, renting ? "임대" : "거주", interestForYear, rentForYear,
                    rentForYear - interestForYear, warn));
        }
        long rentEquity = Math.max(1, cashNeeded - deposit);
        long firstRentYearInterest = Math.round(Math.max(0, loan - deposit) * rate / 100.0);
        double rentalYield = plan == HoldPlan.LIVE_ALWAYS ? 0
                : (monthly * 12 - firstRentYearInterest) * 100.0 / rentEquity;

        double appreciation = req.annualAppreciation() != null ? req.annualAppreciation()
                : in.dongAnnualGrowth() != null ? Math.max(-5, Math.min(8, in.dongAnnualGrowth())) : DEFAULT_APPRECIATION;
        long salePrice = Math.round(price * Math.pow(1 + appreciation / 100.0, HOLD_MONTHS / 12.0));
        long saleCosts = taxCalculator.brokerageFee(salePrice);
        long gain = salePrice - price - tax.amount() - brokerage - saleCosts;
        boolean exemption = houses == 0 || profile.temporaryTwoHouse();
        if (in.adjustedArea() && liveMonths < 24) {
            exemption = false;
        }
        exemption = exemption && salePrice <= EXEMPTION_LIMIT;
        long cgt = exemption || gain <= 0 ? 0 : Math.round(gain * ROUGH_CGT_RATE);
        long netProfit = gain - cgt - totalInterest + totalRent;
        double totalReturn = netProfit * 100.0 / Math.max(1, cashNeeded);

        if (firstTimeRentConflict && plan != HoldPlan.LIVE_ALWAYS) {
            warnings.add("생애최초 감면 뒤 3년 안에 임대하면 감면액(최대 200만 원)을 추징합니다");
        }
        if (in.officialPrice() != null && deposit > in.officialPrice() * RiskChecker.JEONSE_GUARANTEE_MULTIPLIER) {
            warnings.add("임대 보증금이 공시가 126% 한도를 넘어 세입자의 전세보증 가입이 막힙니다");
        }
        if (in.adjustedArea() && plan == HoldPlan.RENT_NOW) {
            warnings.add("조정대상지역에서 바로 임대하면 2년 거주를 못 채워 비과세가 안 되고, 6개월 내 전입 조건과 충돌합니다");
        }
        if (loan == 0 && policy.ltvPercent() == 0) {
            warnings.add(policy.note());
        }
        if (dsr != null && dsr > LoanPolicy.DSR_LIMIT) {
            warnings.add(String.format("스트레스 DSR %.0f%%로 40%% 한도를 넘어 대출이 줄어듭니다", dsr));
        }
        if (!exemption) {
            warnings.add("양도세 비과세 조건을 못 채워 양도세(추정 24%)를 계산에 넣었습니다. 세무사 확인 필요");
        }
        return new Simulation(price, tax.ratePercent(), tax.amount(), tax.reason(), brokerage, ltv, loan,
                policy.note(), rate, cashNeeded, dsr, deposit, monthly, Math.round(rentalYield * 10) / 10.0,
                appreciation, salePrice, saleCosts, gain, exemption, cgt, netProfit,
                Math.round(totalReturn * 10) / 10.0, schedule, years, warnings);
    }

    static long estimateMonthlyRent(AnalysisInputs in, long deposit, double conversionRate) {
        if (in.dongMonthlyRentPpm2() == null) {
            return Math.max(30, Math.round(in.askingPrice() * 0.045 / 12));
        }
        double converted = in.dongMonthlyRentPpm2() * in.area();
        return Math.max(20, Math.round(converted - deposit * conversionRate / 12));
    }

    private static List<Simulation.Step> schedule(HoldPlan plan, int liveMonths) {
        List<Simulation.Step> steps = new ArrayList<>();
        steps.add(new Simulation.Step(0, "매수·잔금", "규제지역 대출은 6개월 안 전입"));
        if (liveMonths > 0) {
            steps.add(new Simulation.Step(1, "전입", "실거주 시작"));
        }
        if (plan != HoldPlan.LIVE_ALWAYS) {
            steps.add(new Simulation.Step(liveMonths, "임대 시작", "2년 계약, 30일 안 임대차 신고"));
            steps.add(new Simulation.Step(liveMonths + 24, "갱신", "계약갱신청구권 2년, 인상 5% 이내"));
            steps.add(new Simulation.Step(HOLD_MONTHS - 2, "매도·등기", "실거주 매수인이면 임대 만기 2개월 전까지 등기 이전"));
        }
        steps.add(new Simulation.Step(HOLD_MONTHS, "매도", "보유 6년"));
        return steps;
    }
}
