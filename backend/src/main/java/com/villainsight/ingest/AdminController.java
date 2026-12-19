package com.villainsight.ingest;

import com.villainsight.trade.domain.TradeKind;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final DataPipeline pipeline;
    private final IngestRunRepository runRepository;
    private final SystemStatus status;

    @Operation(summary = "데이터 준비 상태")
    @GetMapping("/status")
    public SystemStatus.Snapshot status() {
        return status.get();
    }

    @Operation(summary = "최근 수집 이력 50건")
    @GetMapping("/runs")
    public List<IngestRun> runs() {
        return runRepository.findTop50ByOrderByStartedAtDesc();
    }

    @Operation(summary = "실거래 수집 실행 (kinds 비우면 전체)")
    @PostMapping("/ingest/trades")
    public IngestResult collectTrades(@RequestParam(required = false) List<TradeKind> kinds) {
        return kinds == null || kinds.isEmpty() ? pipeline.collectAllTrades() : pipeline.collectTrades(kinds);
    }

    @Operation(summary = "동 점수 재계산")
    @PostMapping("/scores/recompute")
    public IngestResult recompute() {
        return pipeline.recomputeScores();
    }

    @Operation(summary = "규제·지정 구역 다시 수집 (sample: 샘플 생성, live: 브이월드)")
    @PostMapping("/ingest/zones")
    public IngestResult zones() {
        return pipeline.collectZones();
    }

    @Operation(summary = "서울시 정비구역 현황·결정고시·고시공고 다시 수집 (live, SEOUL_OPEN_API_KEY 필요)")
    @PostMapping("/ingest/notices")
    public IngestResult notices() {
        return pipeline.collectNotices();
    }

    @Operation(summary = "지하철역·버스 정류장 다시 수집 (live, SEOUL_OPEN_API_KEY 필요)")
    @PostMapping("/ingest/pois")
    public IngestResult pois() {
        return pipeline.collectPois();
    }

    @Operation(summary = "행정동 인구·세대 다시 수집 (live, 행정안전부 주민등록 통계 API 신청 필요)")
    @PostMapping("/ingest/population")
    public IngestResult population() {
        return pipeline.collectPopulation();
    }

    @Operation(summary = "실거래·매물 지번 좌표 변환으로 행정동 다시 정하기 (live, KAKAO_REST_API_KEY 필요)")
    @PostMapping("/ingest/parcels")
    public IngestResult parcels() {
        return pipeline.locateParcels();
    }

    @Operation(summary = "동별 재개발 추진 소식 수집 (네이버 뉴스, 하루 상한 NAVER_DAILY_LIMIT)")
    @PostMapping("/ingest/news")
    public IngestResult news() {
        return pipeline.collectNews();
    }

    @Operation(summary = "신규 공급(주택인허가) 다시 수집 (live, 건축HUB 주택인허가 API + KAKAO_REST_API_KEY)")
    @PostMapping("/ingest/supply")
    public IngestResult supply() {
        return pipeline.collectSupply();
    }

    @Operation(summary = "시장·마트 물가 다시 수집 (live, SEOUL_OPEN_API_KEY + KAKAO_REST_API_KEY)")
    @PostMapping("/ingest/marts")
    public IngestResult marts() {
        return pipeline.collectMarts();
    }

    @Operation(summary = "공동주택 공시가격 파일 다시 적재 (live, OFFICIAL_PRICE_ZIP)")
    @PostMapping("/ingest/official-prices")
    public IngestResult officialPrices() {
        return pipeline.importOfficialPrices();
    }

    @Operation(summary = "행정동 경계 다시 적재")
    @PostMapping("/ingest/boundaries")
    public IngestResult boundaries() {
        return pipeline.importBoundaries();
    }
}
