package com.villainsight.ingest;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 수집 작업을 실행하고 ingest_run 에 이력을 남긴다. 같은 작업이 동시에 두 번 돌지 않게 막는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IngestRunner {

    private final IngestRunRepository repository;
    private final ConcurrentHashMap<String, Boolean> running = new ConcurrentHashMap<>();

    public IngestResult run(String job, String params, Supplier<IngestResult> work) {
        if (running.putIfAbsent(job, Boolean.TRUE) != null) {
            throw new IllegalStateException("이미 실행 중인 작업입니다: " + job);
        }
        IngestRun run = repository.save(new IngestRun(job, params));
        long started = System.currentTimeMillis();
        try {
            IngestResult result = work.get();
            run.succeed(result.fetched(), result.affected(), result.message());
            log.info("[{}] {} 완료: 받은 {}건, 반영 {}건 ({}ms)", job, params, result.fetched(), result.affected(),
                    System.currentTimeMillis() - started);
            return result;
        } catch (RuntimeException e) {
            run.fail(e.getMessage());
            log.error("[{}] {} 실패", job, params, e);
            throw e;
        } finally {
            repository.save(run);
            running.remove(job);
        }
    }

    public boolean isRunning(String job) {
        return running.containsKey(job);
    }
}
