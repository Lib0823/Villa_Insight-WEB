package com.villainsight.score.api;

import com.villainsight.region.api.dto.RegionDtos.AreaSummary;
import com.villainsight.region.api.dto.RegionDtos.RegionSummary;
import com.villainsight.region.api.dto.RegionDtos.RegionTrend;
import com.villainsight.score.api.dto.ScoreDtos.Recommendation;
import com.villainsight.score.api.dto.ScoreDtos.RegionDetail;
import com.villainsight.score.application.RegionQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "지역")
@RestController
@RequestMapping("/api/regions")
@RequiredArgsConstructor
public class RegionController {

    private final RegionQueryService service;

    @Operation(summary = "지역 검색 (시·구·동 이름)")
    @GetMapping("/search")
    public List<RegionSummary> search(@RequestParam String q, @RequestParam(defaultValue = "20") int limit) {
        return service.search(q, limit);
    }

    @Operation(summary = "추천 순위 (합산 점수 순, 상위 3개 강점 포함)")
    @GetMapping("/recommendations")
    public List<Recommendation> recommendations(@RequestParam(defaultValue = "11") String sido,
                                                @RequestParam(required = false) String sgg,
                                                @RequestParam(defaultValue = "20") int limit) {
        return service.recommendations(sido, sgg, Math.min(limit, 100));
    }

    @Operation(summary = "지도 상단 통계 줄 (scope: sido|sgg|dong)")
    @GetMapping("/summary")
    public AreaSummary summary(@RequestParam(defaultValue = "sido") String scope,
                               @RequestParam(defaultValue = "11") String code) {
        return service.areaSummary(scope, code);
    }

    @Operation(summary = "동 점수 카드 (합산 → 4그룹 → 11항목)")
    @GetMapping("/{admCd}")
    public RegionDetail detail(@PathVariable String admCd) {
        return service.detail(admCd);
    }

    @Operation(summary = "빌라 ㎡당 매매 중위가 월별 추이")
    @GetMapping("/{admCd}/trend")
    public RegionTrend trend(@PathVariable String admCd, @RequestParam(defaultValue = "24") int months) {
        return service.trend(admCd, months);
    }
}
