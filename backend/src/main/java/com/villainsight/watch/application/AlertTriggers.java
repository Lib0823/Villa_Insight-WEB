package com.villainsight.watch.application;

import com.villainsight.common.json.Json;
import com.villainsight.ingest.ScoresRecomputedEvent;
import com.villainsight.ingest.TradesCollectedEvent;
import com.villainsight.listing.analysis.VillaAnalysisService;
import com.villainsight.listing.application.ListingSyncService.ListingsAddedEvent;
import com.villainsight.listing.domain.Listing;
import com.villainsight.listing.domain.ListingRepository;
import com.villainsight.rule.domain.Rule;
import com.villainsight.rule.domain.RuleRepository;
import com.villainsight.watch.domain.Alert;
import com.villainsight.watch.domain.SavedSearch;
import com.villainsight.watch.domain.SavedSearchRepository;
import com.villainsight.watch.domain.SearchCriteria;
import com.villainsight.watch.domain.WatchItem;
import com.villainsight.watch.domain.WatchItemRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/**
 * 알림을 만드는 규칙들:
 * - 저장한 검색 조건에 맞는 새 매물
 * - 관심 지역의 신규 실거래
 * - 관심 지역 동 점수 변화(±30점 이상), 관심 빌라 판정 변화
 * - 마지막 확인일 6개월이 지난 규정
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertTriggers {

    static final double SCORE_CHANGE_THRESHOLD = 30;

    private final AlertService alertService;
    private final SavedSearchRepository savedSearchRepository;
    private final WatchItemRepository watchItemRepository;
    private final ListingRepository listingRepository;
    private final RuleRepository ruleRepository;
    private final VillaAnalysisService analysisService;
    private final JdbcTemplate jdbc;
    private final Json json;

    /** 실거래 피드(TradeFeedListener)가 매물을 만든 뒤에 돈다. */
    @EventListener
    @Order(10)
    public void onTrades(TradesCollectedEvent event) {
        matchSavedSearches(event.since());
        notifyWatchedRegionTrades(event.since());
    }

    @EventListener
    public void onListings(ListingsAddedEvent event) {
        matchSavedSearches(OffsetDateTime.now().minusHours(2));
    }

    @EventListener
    @Transactional
    public void onScores(ScoresRecomputedEvent event) {
        for (WatchItem w : watchItemRepository.findByTargetTypeOrderByCreatedAtDesc(WatchItem.TargetType.REGION)) {
            Double total = jdbc.query("SELECT total FROM region_score WHERE adm_cd = ?",
                    rs -> rs.next() ? rs.getDouble(1) : null, w.getTargetId());
            if (total == null) {
                continue;
            }
            Map<String, Object> snap = snapshot(w);
            Object prev = snap.get("total");
            if (prev instanceof Number p && Math.abs(total - p.doubleValue()) >= SCORE_CHANGE_THRESHOLD) {
                String name = regionName(w.getTargetId());
                alertService.create(Alert.Type.SCORE_CHANGE, name + " 동 점수 " + Math.round(p.doubleValue()) + " → "
                        + Math.round(total), "관심 지역의 합산 점수가 크게 바뀌었습니다", "/map?adm=" + w.getTargetId(),
                        "score:" + w.getTargetId() + ":" + LocalDate.now());
            }
            w.updateSnapshot(json.write(Map.of("total", total)));
        }
        for (WatchItem w : watchItemRepository.findByTargetTypeOrderByCreatedAtDesc(WatchItem.TargetType.LISTING)) {
            try {
                String verdict = analysisService.summarize(Long.parseLong(w.getTargetId())).verdict();
                Object prev = snapshot(w).get("verdict");
                if (prev != null && !prev.equals(verdict)) {
                    alertService.create(Alert.Type.VERDICT_CHANGE, "관심 빌라 판정 변경: " + prev + " → " + verdict,
                            null, "/listings/" + w.getTargetId(), "verdict:" + w.getTargetId() + ":" + verdict);
                }
                w.updateSnapshot(json.write(Map.of("verdict", verdict)));
            } catch (RuntimeException e) {
                log.debug("관심 빌라 판정 갱신 실패 {}: {}", w.getTargetId(), e.getMessage());
            }
        }
        checkRules();
    }

    /**
     * 재확인이 필요한 규정을 한 건의 알림으로 묶는다. 같은 알림을 아직 읽지 않았으면 다시 만들지 않는다
     * (예전에는 날짜가 바뀔 때마다 같은 내용의 알림이 쌓였다).
     */
    void checkRules() {
        LocalDate today = LocalDate.now();
        List<Rule> stale = ruleRepository.findAll().stream().filter(r -> r.needsRecheck(today)).toList();
        if (stale.isEmpty() || alertService.hasUnread(Alert.Type.RULE_RECHECK)) {
            return;
        }
        String titles = stale.stream().limit(3).map(Rule::getTitle).reduce((a, b) -> a + ", " + b).orElse("");
        alertService.create(Alert.Type.RULE_RECHECK, "규정 " + stale.size() + "개 재확인 필요",
                titles + (stale.size() > 3 ? " 외" : "") + ": 마지막 확인일 이후 6개월이 지났습니다", "/regulations",
                "rule-recheck:" + today + ":" + stale.size());
    }

    private void matchSavedSearches(OffsetDateTime since) {
        List<SavedSearch> searches = savedSearchRepository.findAll();
        if (searches.isEmpty()) {
            return;
        }
        List<Listing> fresh = listingRepository.findByCreatedAtAfterAndStatus(since, Listing.Status.ACTIVE);
        for (SavedSearch s : searches) {
            SearchCriteria c = json.read(s.getCriteria(), SearchCriteria.class);
            List<Listing> matched = fresh.stream().filter(c::matches).toList();
            for (Listing l : matched.stream().limit(20).toList()) {
                alertService.create(Alert.Type.NEW_LISTING, "[" + s.getName() + "] " + l.getTitle(),
                        l.getAskingPrice() == null ? null : "가격 " + l.getAskingPrice() + "만 원 · " + l.getSource().label(),
                        "/listings/" + l.getId(), "listing:" + s.getId() + ":" + l.getId());
            }
        }
    }

    private void notifyWatchedRegionTrades(OffsetDateTime since) {
        for (WatchItem w : watchItemRepository.findByTargetTypeOrderByCreatedAtDesc(WatchItem.TargetType.REGION)) {
            Integer n = jdbc.queryForObject("""
                    SELECT count(*) FROM real_trade WHERE adm_cd = ? AND kind = 'VILLA_SALE' AND created_at >= ?
                    """, Integer.class, w.getTargetId(), since);
            if (n != null && n > 0) {
                alertService.create(Alert.Type.REGION_TRADES, regionName(w.getTargetId()) + " 신규 실거래 " + n + "건",
                        "관심 지역에 새 연립다세대 매매 신고가 들어왔습니다", "/map?adm=" + w.getTargetId(),
                        "trades:" + w.getTargetId() + ":" + since.toLocalDate());
            }
        }
    }

    private Map<String, Object> snapshot(WatchItem w) {
        return json.read(w.getSnapshot() == null ? "{}" : w.getSnapshot(), new TypeReference<Map<String, Object>>() {
        });
    }

    private String regionName(String admCd) {
        List<String> names = jdbc.queryForList("SELECT sgg_nm || ' ' || adm_nm FROM region WHERE adm_cd = ?",
                String.class, admCd);
        return names.isEmpty() ? admCd : names.getFirst();
    }
}
