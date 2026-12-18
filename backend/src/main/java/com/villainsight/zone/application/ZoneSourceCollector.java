package com.villainsight.zone.application;

import com.villainsight.ingest.IngestResult;
import com.villainsight.ingest.IngestRunner;
import com.villainsight.zone.source.NoticeSourceAdapter;
import com.villainsight.zone.source.ZoneSourceAdapter;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 정비구역 출처를 먼저 돌리고(구역 이름·사업 코드가 있어야 고시를 이을 수 있다) 고시·공고 출처를 돌린다.
 * 출처마다 ingest_run 기록을 남기고, 하나가 실패해도 나머지는 계속한다.
 */
@Service
@RequiredArgsConstructor
public class ZoneSourceCollector {

    private final List<ZoneSourceAdapter> zoneSources;
    private final List<NoticeSourceAdapter> noticeSources;
    private final RedevelopmentZoneSync zoneSync;
    private final NoticeSync noticeSync;
    private final IngestRunner runner;
    private final JdbcTemplate jdbc;

    public boolean available() {
        return zoneSources.stream().anyMatch(ZoneSourceAdapter::available)
                || noticeSources.stream().anyMatch(NoticeSourceAdapter::available);
    }

    /** 출처에서 받은 정비구역이 이미 있는가(첫 기동 때만 바로 수집한다). */
    public boolean hasData() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM redevelopment_zone WHERE source <> 'SAMPLE'",
                Integer.class);
        return n != null && n > 0;
    }

    public IngestResult collect() {
        IngestResult total = IngestResult.of(0, 0);
        List<String> failures = new ArrayList<>();
        for (ZoneSourceAdapter a : zoneSources) {
            if (a.available()) {
                total = add(total, failures, a.source(), "zone-source", () -> zoneSync.sync(a));
            }
        }
        for (NoticeSourceAdapter a : noticeSources) {
            if (a.available()) {
                total = add(total, failures, a.source(), "notice", () -> noticeSync.sync(a));
            }
        }
        return new IngestResult(total.fetched(), total.affected(),
                failures.isEmpty() ? null : String.join("; ", failures));
    }

    private IngestResult add(IngestResult total, List<String> failures, String source, String job,
            java.util.function.Supplier<IngestResult> work) {
        try {
            return total.plus(runner.run(job, source.toLowerCase(), work::get));
        } catch (RuntimeException e) {
            failures.add(source + ": " + e.getMessage());
            return total;
        }
    }
}
