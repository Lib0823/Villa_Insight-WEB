package com.villainsight.rule.api;

import com.villainsight.rule.api.dto.RuleDtos.ProfileUpdate;
import com.villainsight.rule.api.dto.RuleDtos.ProfileView;
import com.villainsight.rule.api.dto.RuleDtos.RegulationReport;
import com.villainsight.rule.api.dto.RuleDtos.RuleCard;
import com.villainsight.rule.application.ProfileService;
import com.villainsight.rule.application.RegulatedAreaService;
import com.villainsight.rule.application.RuleEngine;
import com.villainsight.rule.application.RuleSearchService;
import com.villainsight.rule.domain.UserProfile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "세금·규제")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RegulationController {

    /** 지역을 고르지 않았을 때 기준 (설계안 예시: 관악구). */
    private static final String DEFAULT_SGG = "11620";

    private final ProfileService profileService;
    private final RuleEngine ruleEngine;
    private final RegulatedAreaService regulatedAreaService;
    private final RuleSearchService searchService;

    @Operation(summary = "내 조건 조회")
    @GetMapping("/profile")
    public ProfileView profile() {
        return profileService.view();
    }

    @Operation(summary = "내 조건 저장")
    @PutMapping("/profile")
    public ProfileView updateProfile(@Valid @RequestBody ProfileUpdate update) {
        return profileService.update(update);
    }

    @Operation(summary = "내 조건 + 지역 기준 규정, 충돌 경고, 요약")
    @GetMapping("/regulations")
    public RegulationReport report(@RequestParam(required = false) String sgg,
                                   @RequestParam(required = false) Long price,
                                   @RequestParam(defaultValue = "45") double area) {
        UserProfile profile = profileService.current();
        long assumed = price != null ? price : profile.getPriceBand() == UserProfile.PriceBand.UNDER_6 ? 30_000 : 75_000;
        return ruleEngine.evaluate(profile, regulatedAreaService.of(sgg == null ? DEFAULT_SGG : sgg), assumed, area);
    }

    @Operation(summary = "규정 검색 (제목·설명·태그)")
    @GetMapping("/regulations/search")
    public List<RuleCard> search(@RequestParam(required = false) String q) {
        return searchService.search(q);
    }

    @Operation(summary = "규정 재확인 완료 표시 (마지막 확인일 = 오늘)")
    @PostMapping("/regulations/{id}/verify")
    public RuleCard verify(@PathVariable Long id) {
        return searchService.markVerified(id);
    }
}
