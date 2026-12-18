package com.villainsight.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 정기 수집: 매일 실거래 → 점수. 매시간 공매·공고 매물(ListingSyncScheduler). */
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
}
