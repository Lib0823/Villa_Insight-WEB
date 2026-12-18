package com.villainsight.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 기동 뒤 백그라운드에서 데이터 파이프라인을 한 번 돌린다. API 는 그 사이에도 응답한다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataBootstrap {

    private final DataPipeline pipeline;
    private final SystemStatus status;

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        Thread.ofVirtual().name("data-bootstrap").start(() -> {
            status.set(SystemStatus.Phase.PREPARING, "데이터 준비 중 (경계 → 실거래 → 점수)");
            try {
                pipeline.bootstrap();
                status.set(SystemStatus.Phase.READY, "준비 완료");
            } catch (RuntimeException e) {
                log.error("데이터 준비 실패", e);
                status.set(SystemStatus.Phase.FAILED, e.getMessage());
            }
        });
    }
}
