package com.villainsight.score.api;

import com.villainsight.region.api.dto.RegionDtos.MapLayer;
import com.villainsight.region.api.dto.RegionDtos.MapValues;
import com.villainsight.region.application.MapOverlayService;
import com.villainsight.score.application.RegionQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "지도")
@RestController
@RequestMapping("/api/map")
@RequiredArgsConstructor
public class MapController {

    private final RegionQueryService service;
    private final MapOverlayService overlayService;

    @Operation(summary = "시·도의 행정동 경계 (GeoJSON)")
    @GetMapping(value = "/boundaries", produces = MediaType.APPLICATION_JSON_VALUE)
    public String boundaries(@RequestParam(defaultValue = "11") String sido) {
        return service.boundariesGeoJson(sido);
    }

    @Operation(summary = "주요 구역 레이어: 정비구역(종류별)과 입주 예정 신규 공급 (GeoJSON)")
    @GetMapping(value = "/overlays", produces = MediaType.APPLICATION_JSON_VALUE)
    public String overlays(@RequestParam(defaultValue = "11") String sido) {
        return overlayService.overlaysGeoJson(sido);
    }

    @Operation(summary = "지도 색칠 기준 목록 (5개)")
    @GetMapping("/layers")
    public List<MapLayer> layers() {
        return RegionQueryService.LAYERS;
    }

    @Operation(summary = "색칠 값: 행정동별 점수와 원값")
    @GetMapping("/values")
    public MapValues values(@RequestParam(defaultValue = "11") String sido,
                            @RequestParam(defaultValue = "TOTAL") String layer) {
        return service.mapValues(sido, layer);
    }

    @Operation(summary = "점수가 계산된 시·도 코드")
    @GetMapping("/sidos")
    public List<String> sidos() {
        return service.availableSidos();
    }
}
