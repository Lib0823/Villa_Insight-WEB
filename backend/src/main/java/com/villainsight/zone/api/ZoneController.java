package com.villainsight.zone.api;

import com.villainsight.zone.api.ZoneDtos.Catalog;
import com.villainsight.zone.api.ZoneDtos.ZoneHit;
import com.villainsight.zone.api.ZoneDtos.NoticeView;
import com.villainsight.zone.application.ZoneNoticeQuery;
import com.villainsight.zone.application.ZoneOverlayService;
import com.villainsight.zone.domain.ZoneLayer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "구역 레이어")
@RestController
@RequestMapping("/api/zones")
@RequiredArgsConstructor
public class ZoneController {

    private final ZoneOverlayService service;
    private final ZoneNoticeQuery notices;

    @Operation(summary = "레이어 목록: 그룹, 색, 투자 의미, 구역 수")
    @GetMapping("/catalog")
    public Catalog catalog(@RequestParam(defaultValue = "11") String sido) {
        return service.catalog(sido);
    }

    @Operation(summary = "행정동과 겹치는 규제·지정 구역 (동 면적 대비 비율 포함)")
    @GetMapping("/regions/{admCd}")
    public List<ZoneHit> zonesInRegion(@PathVariable String admCd) {
        return service.zonesInRegion(admCd);
    }

    @Operation(summary = "행정동에 걸리는 고시·공고 (토지거래허가, 정비구역 지정, 권리산정기준일 등)")
    @GetMapping("/regions/{admCd}/notices")
    public List<NoticeView> regionNotices(@PathVariable String admCd, @RequestParam(defaultValue = "10") int limit) {
        return notices.forRegion(admCd, limit);
    }

    @Operation(summary = "최근 고시·공고")
    @GetMapping("/notices")
    public List<NoticeView> recentNotices(@RequestParam(defaultValue = "20") int limit) {
        return notices.recent(limit);
    }

    @Operation(summary = "레이어 구역 (GeoJSON). layers 는 쉼표로 구분한 레이어 코드")
    @GetMapping(value = "/features", produces = MediaType.APPLICATION_JSON_VALUE)
    public String features(@RequestParam(defaultValue = "11") String sido, @RequestParam String layers) {
        Set<ZoneLayer> requested = EnumSet.noneOf(ZoneLayer.class);
        Arrays.stream(layers.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(code ->
                requested.add(ZoneLayer.parse(code)
                        .orElseThrow(() -> new IllegalArgumentException("알 수 없는 레이어: " + code))));
        return service.features(sido, requested);
    }
}
