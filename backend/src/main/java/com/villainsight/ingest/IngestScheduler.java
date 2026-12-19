package com.villainsight.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 정기 수집: 매일 실거래 → 점수, 매주 규제·지정 구역. 매시간 공매·공고 매물(ListingSyncScheduler). */
@Slf4j
@Component
@RequiredArgsConstructor
public class IngestScheduler {

    private final DataPipeline pipeline;
    private final SystemStatus status;

    @Scheduled(cron = "${app.collect.daily-cron}")
    public void daily() {
        if (status.get().phase() != SystemStatus.Phase.READY) {
            return;
        }
        try {
            pipeline.collectAllTrades();
            pipeline.recomputeScores();
        } catch (RuntimeException e) {
            log.error("일일 수집 실패", e);
        }
    }

    @Scheduled(cron = "${app.seoul.notice-cron}")
    public void dailyNotices() {
        if (status.get().phase() != SystemStatus.Phase.READY) {
            return;
        }
        try {
            pipeline.collectNotices();
        } catch (RuntimeException e) {
            log.error("서울시 정비구역·고시 수집 실패", e);
        }
        try {
            pipeline.collectNews();
        } catch (RuntimeException e) {
            log.error("재개발 소식 수집 실패", e);
        }
    }

    @Scheduled(cron = "${app.vworld.zone-cron}")
    public void weeklyZones() {
        if (status.get().phase() != SystemStatus.Phase.READY) {
            return;
        }
        try {
            pipeline.collectZones();
        } catch (RuntimeException e) {
            log.error("규제·지정 구역 수집 실패", e);
        }
        try {
            pipeline.collectPois();
        } catch (RuntimeException e) {
            log.error("교통 POI 수집 실패", e);
        }
        try {
            pipeline.collectPopulation();
        } catch (RuntimeException e) {
            log.error("인구·세대 수집 실패", e);
        }
        try {
            pipeline.collectMarts();
        } catch (RuntimeException e) {
            log.error("시장·마트 물가 수집 실패", e);
        }
        try {
            pipeline.collectSupply();
        } catch (RuntimeException e) {
            log.error("신규 공급 수집 실패", e);
        }
    }
}
