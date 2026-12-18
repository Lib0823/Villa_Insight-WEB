package com.villainsight.rule.api.dto;

import com.villainsight.rule.domain.UserProfile.FirstTimeBuyer;
import com.villainsight.rule.domain.UserProfile.HoldPlan;
import com.villainsight.rule.domain.UserProfile.HouseHolding;
import com.villainsight.rule.domain.UserProfile.OfficetelDisposal;
import com.villainsight.rule.domain.UserProfile.PriceBand;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

public final class RuleDtos {

    private RuleDtos() {
    }

    public record Option(String value, String label) {
    }

    public record ProfileView(HouseHolding houseHolding, OfficetelDisposal officetelDisposal, PriceBand priceBand,
                              HoldPlan holdPlan, FirstTimeBuyer firstTimeBuyer, Long annualIncome,
                              List<Option> houseHoldingOptions, List<Option> officetelDisposalOptions,
                              List<Option> priceBandOptions, List<Option> holdPlanOptions,
                              List<Option> firstTimeBuyerOptions) {
    }

    public record ProfileUpdate(@NotNull HouseHolding houseHolding, @NotNull OfficetelDisposal officetelDisposal,
                                @NotNull PriceBand priceBand, @NotNull HoldPlan holdPlan,
                                @NotNull FirstTimeBuyer firstTimeBuyer, Long annualIncome) {
    }

    public record RuleCard(Long id, String code, String kind, String stage, String stageLabel, String title,
                           String description, String myCase, String severity, boolean applicable,
                           String legalBasis, String sourceUrl, List<String> tags, LocalDate effectiveFrom,
                           LocalDate lastVerified, boolean needsRecheck) {
    }

    public record Summary(String regionLabel, String sggName, double acqTaxRate, long acqTaxAmount, String acqTaxReason,
                          double ltvPercent, long maxLoan, String loanNote, String exemptionCondition,
                          long assumedPrice) {
    }

    public record RegulationReport(Summary summary, List<RuleCard> conflicts, List<RuleCard> rules,
                                   List<RuleCard> recentlyChanged) {
    }
}
