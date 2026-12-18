package com.villainsight.trade.application;

import com.villainsight.common.config.AppProperties;
import com.villainsight.ingest.IngestResult;
import com.villainsight.region.application.RegionResolver;
import com.villainsight.trade.domain.RealTradeRepository;
import com.villainsight.trade.domain.TradeKind;
import com.villainsight.trade.domain.TradeRecord;
import com.villainsight.trade.infra.TradeSourceClient;
import com.villainsight.trade.infra.TradeWriter;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 실거래 수집: 원천 호출 → 행정동 매핑 → upsert.
 * 신고는 계약 후 30일 안에 들어오고 해제 신고는 더 늦게 오므로, 매일 최근 3개월을 다시 받는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TradeIngestService {

    private static final int RECENT_MONTHS = 3;

    private final TradeSourceClient sourceClient;
    private final TradeWriter writer;
    private final RegionResolver regionResolver;
    private final RealTradeRepository tradeRepository;
    private final AppProperties properties;

    public IngestResult ingest(TradeKind kind, String lawdCd, YearMonth ym) {
        List<TradeRecord> records = sourceClient.fetch(kind, lawdCd, ym);
        int affected = writer.upsert(records,
                (sgg, umd) -> regionResolver.resolve(sgg, umd).orElse(null));
        return IngestResult.of(records.size(), affected);
    }

    /** 처음이면 months-back 만큼, 이미 있으면 최근 3개월을 수집한다. */
    public IngestResult collect(List<TradeKind> kinds) {
        IngestResult total = IngestResult.of(0, 0);
        List<String> failures = new ArrayList<>();
        for (TradeKind kind : kinds) {
            int months = tradeRepository.countByKind(kind) == 0 ? properties.collect().monthsBack() : RECENT_MONTHS;
            for (String lawd : properties.collect().lawdCodeList()) {
                for (YearMonth ym : recentMonths(months)) {
                    try {
                        total = total.plus(ingest(kind, lawd, ym));
                    } catch (RuntimeException e) {
                        failures.add(kind + "/" + lawd + "/" + ym + ": " + e.getMessage());
                        log.warn("실거래 수집 실패 {} {} {}: {}", kind, lawd, ym, e.getMessage());
                    }
                }
            }
        }
        String message = failures.isEmpty() ? null
                : "실패 " + failures.size() + "건, 첫 실패: " + failures.getFirst();
        return new IngestResult(total.fetched(), total.affected(), message);
    }

    static List<YearMonth> recentMonths(int months) {
        YearMonth now = YearMonth.now();
        List<YearMonth> list = new ArrayList<>();
        for (int i = months - 1; i >= 0; i--) {
            list.add(now.minusMonths(i));
        }
        return list;
    }
}
