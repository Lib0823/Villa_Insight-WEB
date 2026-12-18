package com.villainsight.ingest;

import java.time.OffsetDateTime;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/** 기동 직후 데이터 준비 상태. 프론트가 '준비 중' 화면을 띄우는 데 쓴다. */
@Component
public class SystemStatus {

    public enum Phase {
        STARTING, PREPARING, READY, FAILED
    }

    public record Snapshot(Phase phase, String message, OffsetDateTime updatedAt) {
    }

    private final AtomicReference<Snapshot> current =
            new AtomicReference<>(new Snapshot(Phase.STARTING, "기동 중", OffsetDateTime.now()));

    public void set(Phase phase, String message) {
        current.set(new Snapshot(phase, message, OffsetDateTime.now()));
    }

    public Snapshot get() {
        return current.get();
    }
}
