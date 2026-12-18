package com.villainsight.listing.application;

import com.villainsight.ingest.IngestResult;
import com.villainsight.ingest.IngestRunner;
import com.villainsight.ingest.SystemStatus;
import com.villainsight.listing.source.ListingSourceAdapter;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 자동 매물 소스(온비드 매시간, LH 공고) 동기화. sample 모드에는 어댑터가 없다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ListingSyncService {

    private final List<ListingSourceAdapter> adapters;
    private final ListingService listingService;
    private final IngestRunner runner;
    private final SystemStatus status;
    private final ApplicationEventPublisher events;

    public IngestResult syncAll() {
        IngestResult total = IngestResult.of(0, 0);
        List<String> failures = new ArrayList<>();
        for (ListingSourceAdapter adapter : adapters) {
            try {
                total = total.plus(runner.run("listing-" + adapter.source().name().toLowerCase(), null, () -> {
                    var drafts = adapter.fetch();
                    return IngestResult.of(drafts.size(), listingService.upsertDrafts(adapter.source(), drafts));
                }));
            } catch (RuntimeException e) {
                failures.add(adapter.source() + ": " + e.getMessage());
            }
        }
        if (total.affected() > 0) {
            events.publishEvent(new ListingsAddedEvent());
        }
        return new IngestResult(total.fetched(), total.affected(), failures.isEmpty() ? null : String.join("; ", failures));
    }

    @Scheduled(cron = "${app.collect.hourly-cron}")
    public void hourly() {
        if (status.get().phase() == SystemStatus.Phase.READY && !adapters.isEmpty()) {
            syncAll();
        }
    }

    /** 새 매물이 들어왔다(저장한 검색 조건 알림용). */
    public record ListingsAddedEvent() {
    }
}
