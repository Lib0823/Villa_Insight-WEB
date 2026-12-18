package com.villainsight.rule.application;

import com.villainsight.common.json.Json;
import com.villainsight.rule.api.dto.RuleDtos.RegulationReport;
import com.villainsight.rule.api.dto.RuleDtos.RuleCard;
import com.villainsight.rule.api.dto.RuleDtos.Summary;
import com.villainsight.rule.application.LoanPolicy.LoanTerms;
import com.villainsight.rule.application.TaxCalculator.AcquisitionTax;
import com.villainsight.rule.domain.RegulatedArea;
import com.villainsight.rule.domain.Rule;
import com.villainsight.rule.domain.RuleRepository;
import com.villainsight.rule.domain.UserProfile;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

/**
 * 내 조건 + 지역 → 해당 규정, 계획 충돌 경고, 요약(취득세·LTV·비과세 조건).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RuleEngine {

    private static final Pattern VARIABLE = Pattern.compile("\\{\\{(\\w+)}}");
    private static final Map<String, String> STAGE_LABELS = Map.of(
            "ACQUIRE", "취득", "LOAN", "대출", "HOLD", "보유·임대", "SELL", "매도", "REDEV", "재개발", "CONTRACT", "계약 전");
    private static final List<String> STAGE_ORDER = List.of("CONTRACT", "ACQUIRE", "LOAN", "HOLD", "SELL", "REDEV");

    private final RuleRepository ruleRepository;
    private final TaxCalculator taxCalculator;
    private final LoanPolicy loanPolicy;
    private final Json json;

    public RegulationReport evaluate(UserProfile profile, RegulatedArea area, long price, double areaM2) {
        Map<String, Object> context = context(profile, area);
        boolean firstTime = profile.getFirstTimeBuyer() == UserProfile.FirstTimeBuyer.YES;
        AcquisitionTax tax = taxCalculator.acquisition(price, areaM2, profile.effectiveHouseCountAtPurchase(),
                area.adjusted(), profile.temporaryTwoHouse(), firstTime);
        LoanTerms loan = loanPolicy.terms(price, area.adjusted(), profile.effectiveHouseCountAtPurchase(), firstTime);
        String exemption = area.adjusted() ? "2년 보유와 2년 거주를 모두 채워야 합니다" : "2년 보유만 채우면 됩니다";

        Map<String, String> variables = new HashMap<>();
        variables.put("acqTaxRate", String.format("%.2f%%", tax.ratePercent()));
        variables.put("acqTaxReason", tax.reason());
        variables.put("regionLabel", area.label());
        variables.put("sggName", area.sggNm() == null ? "이 지역" : area.sggNm());
        variables.put("holdPlanLabel", profile.getHoldPlan().label());
        variables.put("officetelDisposalLabel", profile.getOfficetelDisposal().label());
        variables.put("ltvRate", String.format("%.0f%%", loan.ltvPercent()));
        variables.put("exemptionCondition", exemption);

        LocalDate today = LocalDate.now();
        List<RuleCard> cards = ruleRepository.findAllByOrderByIdAsc().stream()
                .filter(r -> r.isActive(today))
                .map(r -> toCard(r, matches(r, context), variables, today))
                .toList();
        List<RuleCard> conflicts = cards.stream().filter(c -> "CONFLICT".equals(c.kind()) && c.applicable()).toList();
        List<RuleCard> rules = cards.stream().filter(c -> "RULE".equals(c.kind()))
                .sorted(Comparator.comparingInt((RuleCard c) -> STAGE_ORDER.indexOf(c.stage()))
                        .thenComparing(c -> !c.applicable()))
                .toList();
        List<RuleCard> recent = cards.stream()
                .filter(c -> c.effectiveFrom() != null && c.effectiveFrom().isAfter(today.minusMonths(18)))
                .sorted(Comparator.comparing(RuleCard::effectiveFrom).reversed())
                .toList();
        Summary summary = new Summary(area.label(), area.sggNm(), tax.ratePercent(), tax.amount(), tax.reason(),
                loan.ltvPercent(), loan.maxLoan(), loan.note(), exemption, price);
        return new RegulationReport(summary, conflicts, rules, recent);
    }

    public RuleCard toPlainCard(Rule r) {
        return toCard(r, false, Map.of(), LocalDate.now());
    }

    static Map<String, Object> context(UserProfile p, RegulatedArea area) {
        Map<String, Object> c = new HashMap<>();
        c.put("houseHolding", p.getHouseHolding().name());
        c.put("officetelDisposal", p.getOfficetelDisposal().name());
        c.put("priceBand", p.getPriceBand().name());
        c.put("holdPlan", p.getHoldPlan().name());
        c.put("firstTimeBuyer", p.getFirstTimeBuyer().name());
        c.put("adjustedArea", area.adjusted());
        c.put("landPermit", area.landPermit());
        return c;
    }

    private boolean matches(Rule rule, Map<String, Object> context) {
        JsonNode condition = json.mapper().readTree(rule.getCondition());
        return ConditionEvaluator.matches(condition, context);
    }

    private RuleCard toCard(Rule r, boolean applicable, Map<String, String> variables, LocalDate today) {
        String myCase = applicable && r.getMyCaseTemplate() != null ? fill(r.getMyCaseTemplate(), variables) : null;
        List<String> tags = r.getTags() == null ? List.of() : Arrays.stream(r.getTags().split(",")).map(String::trim)
                .toList();
        return new RuleCard(r.getId(), r.getCode(), r.getKind(), r.getStage(), STAGE_LABELS.get(r.getStage()),
                r.getTitle(), r.getDescription(), myCase, r.getSeverity(), applicable, r.getLegalBasis(),
                r.getSourceUrl(), tags, r.getEffectiveFrom(), r.getLastVerified(), r.needsRecheck(today));
    }

    static String fill(String template, Map<String, String> variables) {
        Matcher m = VARIABLE.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(variables.getOrDefault(m.group(1), "확인 필요")));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
