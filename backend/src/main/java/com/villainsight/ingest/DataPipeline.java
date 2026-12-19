package com.villainsight.ingest;

import com.villainsight.geo.ParcelLocationService;
import com.villainsight.poi.SeoulTransitCollector;
import com.villainsight.population.MoisPopulationCollector;
import java.util.function.Supplier;

import com.villainsight.common.config.AppProperties;
import com.villainsight.region.application.BoundaryImporter;
import com.villainsight.region.application.RegionResolver;
import com.villainsight.region.domain.RegionRepository;
import com.villainsight.sample.SampleDataSeeder;
import com.villainsight.sample.SampleWorld;
import com.villainsight.sample.SampleZoneSeeder;
import com.villainsight.score.application.ScoreService;
import com.villainsight.trade.application.TradeIngestService;
import com.villainsight.trade.domain.TradeKind;
import com.villainsight.zone.application.ZoneCollectService;
import com.villainsight.zone.application.ZoneSourceCollector;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 데이터 파이프라인: 경계 → (샘플) 기준 데이터 → 규제·지정 구역 → 실거래 → 점수. 각 단계는 ingest_run 에 기록된다.
 * 실거래 뒤에는 TradesCollectedEvent 로 매물 피드·알림이, 점수 뒤에는 ScoresRecomputedEvent 로 알림이 이어진다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataPipeline {

    private final AppProperties properties;
    private final IngestRunner runner;
    private final BoundaryImporter boundaryImporter;
    private final RegionRepository regionRepository;
    private final RegionResolver regionResolver;
    private final SampleWorld sampleWorld;
    private final SampleDataSeeder sampleDataSeeder;
    private final SampleZoneSeeder sampleZoneSeeder;
    private final ZoneCollectService zoneCollectService;
    private final ZoneSourceCollector zoneSourceCollector;
    private final TradeIngestService tradeIngestService;
    private final ScoreService scoreService;
    private final ApplicationEventPublisher events;
    private final SeoulTransitCollector transitCollector;
    private final MoisPopulationCollector populationCollector;
    private final ParcelLocationService parcelLocations;

    public IngestResult importBoundaries() {
        IngestResult result = runner.run("boundary", properties.boundary().geojsonPath(),
                () -> IngestResult.of(0, boundaryImporter.importAll()));
        regionResolver.evict();
        sampleWorld.reset();
        return result;
    }

    public IngestResult seedSample() {
        return runner.run("sample-seed", "seed=" + properties.sample().seed(), () -> {
            sampleDataSeeder.seed();
            return IngestResult.of(0, 0);
        });
    }

    /** 규제·지정 구역. sample 은 샘플 생성, live 는 브이월드 키가 있을 때만 수집한다. */
    public IngestResult collectZones() {
        if (properties.isSampleMode()) {
            return runner.run("zone", "sample", () -> IngestResult.of(0, sampleZoneSeeder.seed()));
        }
        if (!zoneCollectService.available()) {
            log.info("VWORLD_API_KEY 가 없어 규제·지정 구역 수집을 건너뜁니다.");
            return IngestResult.of(0, 0);
        }
        return runner.run("zone", "vworld", () -> zoneCollectService.collect(properties.collect().lawdCodeList()));
    }

    /**
     * 서울시 정비구역 현황과 고시·공고(토지거래허가, 정비구역 지정, 권리산정기준일). sample 모드는 샘플 구역과 함께 이미 만들어진다.
     */
    public IngestResult collectNotices() {
        if (properties.isSampleMode()) {
            return IngestResult.of(0, 0);
        }
        if (!zoneSourceCollector.available()) {
            log.info("SEOUL_OPEN_API_KEY 가 없어 서울시 정비구역·고시 수집을 건너뜁니다.");
            return IngestResult.of(0, 0);
        }
        return zoneSourceCollector.collect();
    }

    /** 지하철역·버스 정류장(live, 서울 열린데이터광장 키). */
    public IngestResult collectPois() {
        if (!transitCollector.available()) {
            return IngestResult.of(0, 0);
        }
        return runner.run("poi", "seoul-transit", transitCollector::collect);
    }

    /** 행정동 인구·세대·1인 세대(live, 공공데이터포털 행정안전부 주민등록 통계). */
    public IngestResult collectPopulation() {
        if (!populationCollector.available()) {
            return IngestResult.of(0, 0);
        }
        return runner.run("population", "mois", populationCollector::collect);
    }

    /** 실거래·매물 지번을 좌표로 바꿔 행정동을 다시 정한다(live, 카카오 REST 키). */
    public IngestResult locateParcels() {
        if (properties.isSampleMode() || !parcelLocations.available()) {
            return IngestResult.of(0, 0);
        }
        return runner.run("parcel", "kakao", parcelLocations::locateAll);
    }

    public IngestResult collectTrades(List<TradeKind> kinds) {
        OffsetDateTime since = OffsetDateTime.now();
        IngestResult result = runner.run("trade", kinds.toString(), () -> tradeIngestService.collect(kinds));
        tryRun("지번 좌표", this::locateParcels);
        events.publishEvent(new TradesCollectedEvent(since));
        return result;
    }

    public IngestResult collectAllTrades() {
        return collectTrades(Arrays.asList(TradeKind.values()));
    }

    public IngestResult recomputeScores() {
        IngestResult result = runner.run("score", "all-regions", scoreService::recompute);
        events.publishEvent(new ScoresRecomputedEvent());
        return result;
    }

    /** 처음 기동 때 비어 있는 단계만 채운다. */
    public void bootstrap() {
        if (regionRepository.count() == 0) {
            if (!boundaryImporter.boundaryFileExists()) {
                log.warn("행정동 경계 파일이 없어 지도 데이터를 만들 수 없습니다. scripts/download-boundaries.sh 를 실행하세요.");
                return;
            }
            importBoundaries();
        }
        if (properties.isSampleMode() && !sampleDataSeeder.isSeeded()) {
            seedSample();
        }
        boolean zonesMissing = properties.isSampleMode()
                ? !sampleZoneSeeder.isSeeded()
                : zoneCollectService.available() && !zoneCollectService.hasData();
        if (zonesMissing) {
            collectZones();
        }
        if (!properties.isSampleMode() && !zoneSourceCollector.hasData()) {
            collectNotices();
        }
        if (transitCollector.available() && !transitCollector.hasData()) {
            tryRun("교통 POI", this::collectPois);
        }
        if (populationCollector.available() && !populationCollector.hasData()) {
            tryRun("인구·세대", this::collectPopulation);
        }
        collectAllTrades();
        recomputeScores();
    }

    /** 부가 데이터는 실패해도(예: API 미신청) 실거래·점수 단계는 계속한다. */
    private void tryRun(String name, Supplier<IngestResult> step) {
        try {
            step.get();
        } catch (RuntimeException e) {
            log.warn("{} 수집 실패, 건너뜁니다: {}", name, e.getMessage());
        }
    }
}
