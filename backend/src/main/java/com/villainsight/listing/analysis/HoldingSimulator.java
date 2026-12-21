package com.villainsight.listing.analysis;

import com.villainsight.rule.application.LoanPolicy;
import com.villainsight.rule.application.LoanPolicy.LoanTerms;
import com.villainsight.rule.application.HoldingTaxCalculator;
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

    private final TaxCalculator taxCalculator;
    private final LoanPolicy loanPolicy;
    private final HoldingTaxCalculator holdingTax;

    public Simulation simulate(AnalysisInputs in, UserProfile profile, SimulationRequest req, double conversionRate) {
        long price = req.price() != null ? req.price() : in.askingPrice();
        boolean firstTime = profile.getFirstTimeBuyer() == UserProfile.FirstTimeBuyer.YES;
        int houses = profile.effectiveHouseCountAtPurchase();
        AcquisitionTax tax = taxCalculator.acquisition(price, in.area(), houses, in.adjustedArea(),
                profile.temporaryTwoHouse(), firstTime);
        long brokerage = taxCalculator.brokerageFee(price);
        LoanTerms policy = loanPolicy.terms(price, in.adjustedArea(), houses, firstTime);
        boolean gap = req.gapMode();
        double ltv = gap ? 0 : req.ltvPercent() != null ? Math.min(req.ltvPercent(), policy.ltvPercent())
                : policy.ltvPercent();
        long loan = gap ? 0 : Math.min(Math.round(price * ltv / 100.0), policy.maxLoan());
        double rate = req.interestRate() != null ? req.interestRate() : DEFAULT_INTEREST;
        long gapDeposit = 0;
        if (gap) {
            Double ratio = in.effectiveJeonseRatio();
            long market = Math.round(price * (ratio == null ? 0.6 : Math.min(ratio, 0.9)));
            // 세입자가 전세보증에 들 수 있는 한도(공시가 126%)를 넘는 전세금은 받기 어렵다.
            long guaranteeCap = in.officialPrice() == null ? market
                    : Math.round(in.officialPrice() * RiskChecker.JEONSE_GUARANTEE_MULTIPLIER);
            gapDeposit = req.rentDeposit() != null ? req.rentDeposit() : Math.min(market, guaranteeCap);
        }
        long cashNeeded = price + tax.amount() + brokerage - loan - gapDeposit;
        long annualInterest = Math.round(loan * rate / 100.0);
        Double dsr = profile.getAnnualIncome() == null || profile.getAnnualIncome() <= 0 ? null
                : loanPolicy.annualPayment(loan, rate, in.adjustedArea()) * 100.0 / profile.getAnnualIncome();

        long deposit = gap ? gapDeposit : req.rentDeposit() != null ? req.rentDeposit() : DEFAULT_RENT_DEPOSIT;
        long monthly = gap ? (req.monthlyRent() != null ? req.monthlyRent() : 0)
                : req.monthlyRent() != null ? req.monthlyRent() : estimateMonthlyRent(in, deposit, conversionRate);

        HoldPlan plan = gap ? HoldPlan.RENT_NOW : profile.getHoldPlan();
        boolean oneHouse = houses == 0;
        double appreciation = req.annualAppreciation() != null ? req.annualAppreciation()
                : in.dongAnnualGrowth() != null ? Math.max(-5, Math.min(8, in.dongAnnualGrowth())) : DEFAULT_APPRECIATION;
        long officialNow = in.officialPrice() != null ? in.officialPrice() : Math.round(price * 0.69);
        int liveMonths = switch (plan) {
            case LIVE_2Y_THEN_RENT -> 24;
            case LIVE_ALWAYS -> HOLD_MONTHS;
            case RENT_NOW -> 0;
        };
        List<Simulation.Step> schedule = gap ? gapSchedule() : schedule(plan, liveMonths);
        List<Simulation.YearRow> years = new ArrayList<>();
        long totalRent = 0;
        long totalInterest = 0;
        long totalHoldingTax = 0;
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
            long interestForYear = gap ? 0
                    : renting ? Math.round(Math.max(0, loan - deposit) * rate / 100.0) : annualInterest;
            long official = Math.round(officialNow * Math.pow(1 + appreciation / 100.0, year - 1));
            long holdingTaxForYear = holdingTax.propertyTax(official, oneHouse);
            totalRent += rentForYear;
            totalInterest += interestForYear;
            totalHoldingTax += holdingTaxForYear;
            boolean warn = renting && firstTimeRentConflict && startMonth < 36;
            years.add(new Simulation.YearRow(year, renting ? (gap ? "전세" : "임대") : "거주", interestForYear,
                    rentForYear, holdingTaxForYear, rentForYear - interestForYear - holdingTaxForYear, warn));
        }
        long rentEquity = Math.max(1, gap ? cashNeeded : cashNeeded - deposit);
        long firstRentYearInterest = Math.round(Math.max(0, loan - deposit) * rate / 100.0);
        if (gap) {
            firstRentYearInterest = 0;
        }
        long firstYearHoldingTax = years.isEmpty() ? 0 : years.getFirst().holdingTax();
        double rentalYield = plan == HoldPlan.LIVE_ALWAYS ? 0
                : (monthly * 12 - firstRentYearInterest - firstYearHoldingTax) * 100.0 / rentEquity;

        long salePrice = Math.round(price * Math.pow(1 + appreciation / 100.0, HOLD_MONTHS / 12.0));
        long saleCosts = taxCalculator.brokerageFee(salePrice);
        long gain = salePrice - price - tax.amount() - brokerage - saleCosts;
        boolean exemption = houses == 0 || profile.temporaryTwoHouse();
        if (in.adjustedArea() && liveMonths < 24) {
            exemption = false;
        }
        // 비과세가 안 되고 팔 때도 다른 집을 가진 채라면(일시적 2주택 처분 계획 없음) 조정대상지역 중과 대상이다.
        int housesAtSale = profile.temporaryTwoHouse() ? 1 : houses + 1;
        int heavyHouses = !exemption && in.adjustedArea() && housesAtSale >= 2 ? housesAtSale : 0;
        var cgtResult = holdingTax.capitalGains(gain, salePrice, HOLD_MONTHS / 12, liveMonths / 12, exemption,
                heavyHouses);
        long cgt = cgtResult.tax();
        long netProfit = gain - cgt - totalInterest + totalRent - totalHoldingTax;
        double totalReturn = netProfit * 100.0 / Math.max(1, cashNeeded);
        double annualized = cashNeeded <= 0 ? 0
                : (Math.pow(Math.max(0.0001, 1 + netProfit / (double) cashNeeded), 12.0 / HOLD_MONTHS) - 1) * 100;

        if (firstTimeRentConflict && plan != HoldPlan.LIVE_ALWAYS) {
            warnings.add("생애최초 감면 뒤 3년 안에 임대하면 감면액(최대 200만 원)을 추징합니다");
        }
        if (!gap && in.officialPrice() != null && deposit > in.officialPrice() * RiskChecker.JEONSE_GUARANTEE_MULTIPLIER) {
            warnings.add("임대 보증금이 공시가 126% 한도를 넘어 세입자의 전세보증 가입이 막힙니다");
        }
        if (!gap && in.adjustedArea() && plan == HoldPlan.RENT_NOW) {
            warnings.add("조정대상지역에서 바로 임대하면 2년 거주를 못 채워 비과세가 안 되고, 6개월 내 전입 조건과 충돌합니다");
        }
        if (!gap && loan > 0 && in.adjustedArea() && houses == 1
                && profile.getOfficetelDisposal() == UserProfile.OfficetelDisposal.KEEP) {
            warnings.add("규제지역 1주택자 대출은 기존 집을 6개월 안에 처분하는 조건입니다. 계속 보유 계획이면 이 대출이 안 나올 수 있습니다"
                    + " (주거용 오피스텔을 주택 수에 넣는지는 은행에 확인)");
        }
        if (loan == 0 && policy.ltvPercent() == 0) {
            warnings.add(policy.note());
        }
        if (dsr != null && dsr > LoanPolicy.DSR_LIMIT) {
            warnings.add(String.format("스트레스 DSR %.0f%%로 40%% 한도를 넘어 대출이 줄어듭니다", dsr));
        }
        if (heavyHouses >= 2 && gain > 0) {
            warnings.add("다른 집을 가진 채 조정대상지역 주택을 팔면 양도세가 중과됩니다(" + (heavyHouses >= 3 ? "+30%p" : "+20%p")
                    + ", 장기보유공제 없음). 2027~2028년 한시 완화가 예정돼 있으니 매도 시점 세율은 세무사 확인 필요");
        } else if (!exemption) {
            warnings.add("양도세 비과세 조건을 못 채워 누진세율로 양도세를 계산했습니다. 다주택 중과 여부는 세무사 확인 필요");
        } else if (salePrice > EXEMPTION_LIMIT) {
            warnings.add("양도가가 12억을 넘어 초과분에 양도세를 계산했습니다");
        }
        if (holdingTax.comprehensiveTaxLikely(officialNow, oneHouse)) {
            warnings.add("공시가가 종부세 기본공제를 넘을 수 있어 종부세는 따로 확인하세요");
        }
        if (gap) {
            long limit = in.officialPrice() == null ? 0 : Math.round(in.officialPrice() * RiskChecker.JEONSE_GUARANTEE_MULTIPLIER);
            if (in.officialPrice() != null && deposit > limit) {
                warnings.add("전세금이 공시가 126%(" + limit + "만 원)를 넘어 세입자 보증 가입이 안 됩니다. 실제 받을 수 있는 전세금은 더 낮습니다");
            } else if (req.rentDeposit() == null && in.officialPrice() != null && deposit == limit) {
                warnings.add("시세 전세금이 공시가 126% 보증 한도에 걸려 전세금을 " + limit + "만 원으로 잡았습니다");
            }
            warnings.add("갭투자는 전세금 반환 의무가 있습니다. 전세가가 떨어지면 차액을 돌려줄 현금이 필요합니다");
            if (in.adjustedArea()) {
                warnings.add("조정대상지역 전세 낀 매수는 실거주 요건이 있는 대출을 쓸 수 없고 비과세 거주요건도 못 채웁니다");
            }
        }
        return new Simulation(price, tax.ratePercent(), tax.amount(), tax.reason(), brokerage, ltv, loan,
                policy.note(), rate, cashNeeded, dsr, deposit, monthly, Math.round(rentalYield * 10) / 10.0,
                appreciation, salePrice, saleCosts, gain, exemption, cgt, netProfit,
                Math.round(totalReturn * 10) / 10.0, schedule, years, warnings, gap,
                firstYearHoldingTax, totalHoldingTax, cgtResult.basis(), Math.round(annualized * 10) / 10.0);
    }

    static long estimateMonthlyRent(AnalysisInputs in, long deposit, double conversionRate) {
        if (in.dongMonthlyRentPpm2() == null) {
            return Math.max(30, Math.round(in.askingPrice() * 0.045 / 12));
        }
        double converted = in.dongMonthlyRentPpm2() * in.area();
        return Math.max(20, Math.round(converted - deposit * conversionRate / 12));
    }

    private static List<Simulation.Step> gapSchedule() {
        return List.of(
                new Simulation.Step(0, "매수·전세 계약", "잔금일에 세입자 보증금으로 잔금, 확정일자·전입은 세입자"),
                new Simulation.Step(24, "전세 만기·갱신", "계약갱신청구권 2년, 인상 5% 이내. 역전세면 차액 반환"),
                new Simulation.Step(48, "재계약", "시세로 새 전세 계약"),
                new Simulation.Step(HOLD_MONTHS, "매도", "보유 6년, 세입자 승계 또는 만기 맞춰 매도"));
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
