package com.villainsight.watch.application;

import com.villainsight.common.json.Json;
import com.villainsight.common.web.NotFoundException;
import com.villainsight.listing.analysis.VillaAnalysisService;
import com.villainsight.listing.analysis.VillaAnalysisService.AnalysisSummary;
import com.villainsight.listing.domain.Listing;
import com.villainsight.listing.domain.ListingRepository;
import com.villainsight.score.application.RegionQueryService;
import com.villainsight.watch.api.dto.WatchDtos.AlertRuleView;
import com.villainsight.watch.api.dto.WatchDtos.AlertView;
import com.villainsight.watch.api.dto.WatchDtos.SavedSearchCreate;
import com.villainsight.watch.api.dto.WatchDtos.SavedSearchView;
import com.villainsight.watch.api.dto.WatchDtos.WatchCreate;
import com.villainsight.watch.api.dto.WatchDtos.WatchOverview;
import com.villainsight.watch.api.dto.WatchDtos.WatchedListing;
import com.villainsight.watch.api.dto.WatchDtos.WatchedRegion;
import com.villainsight.watch.domain.SavedSearch;
import com.villainsight.watch.domain.SavedSearchRepository;
import com.villainsight.watch.domain.SearchCriteria;
import com.villainsight.watch.domain.WatchItem;
import com.villainsight.watch.domain.WatchItem.TargetType;
import com.villainsight.watch.domain.WatchItemRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 내 관심: 관심 빌라·지역, 나란히 비교, 저장한 검색 조건, 알림. */
@Slf4j
@Service
@RequiredArgsConstructor
public class WatchService {

    private final WatchItemRepository watchRepository;
    private final SavedSearchRepository savedSearchRepository;
    private final ListingRepository listingRepository;
    private final VillaAnalysisService analysisService;
    private final RegionQueryService regionQueryService;
    private final AlertService alertService;
    private final JdbcTemplate jdbc;
    private final Json json;

    @Transactional(readOnly = true)
    public WatchOverview overview() {
        return new WatchOverview(alertService.unreadCount(), alerts(), listings(), regions(), savedSearches(),
                alertRules());
    }

    @Transactional
    public Long add(WatchCreate c) {
        TargetType type = TargetType.valueOf(c.targetType());
        return watchRepository.findByTargetTypeAndTargetId(type, c.targetId()).map(WatchItem::getId)
                .orElseGet(() -> watchRepository.save(new WatchItem(type, c.targetId(), c.note(), "{}")).getId());
    }

    @Transactional
    public void remove(String targetType, String targetId) {
        watchRepository.findByTargetTypeAndTargetId(TargetType.valueOf(targetType), targetId)
                .ifPresent(watchRepository::delete);
    }

    @Transactional
    public void setCompare(Long watchId, boolean inCompare) {
        watchRepository.findById(watchId).orElseThrow(() -> new NotFoundException("관심 항목이 없습니다: " + watchId))
                .toggleCompare(inCompare);
    }

    @Transactional
    public SavedSearchView saveSearch(SavedSearchCreate c) {
        SavedSearch s = savedSearchRepository.save(new SavedSearch(c.name(), json.write(c.criteria())));
        return toView(s);
    }

    @Transactional
    public void deleteSearch(Long id) {
        savedSearchRepository.deleteById(id);
    }

    public List<AlertView> alerts() {
        return alertService.recent().stream().map(a -> new AlertView(a.getId(), a.getAlertType().name(), a.getTitle(),
                a.getBody(), a.getLink(), a.isRead(), a.getCreatedAt())).toList();
    }

    private List<WatchedListing> listings() {
        return watchRepository.findByTargetTypeOrderByCreatedAtDesc(TargetType.LISTING).stream().map(w -> {
            Long id = Long.parseLong(w.getTargetId());
            Listing l = listingRepository.findById(id).orElse(null);
            AnalysisSummary summary = null;
            try {
                summary = l == null ? null : analysisService.summarize(id);
            } catch (RuntimeException e) {
                log.debug("관심 빌라 요약 실패 {}: {}", id, e.getMessage());
            }
            return new WatchedListing(w.getId(), id, l == null ? "삭제된 매물" : l.getTitle(),
                    l == null ? null : l.getAskingPrice(), w.getNote(), w.isInCompare(), w.getCreatedAt(), summary);
        }).toList();
    }

    private List<WatchedRegion> regions() {
        return watchRepository.findByTargetTypeOrderByCreatedAtDesc(TargetType.REGION).stream().map(w -> {
            String adm = w.getTargetId();
            Map<String, Double> items = new LinkedHashMap<>();
            jdbc.query("SELECT metric, score FROM region_metric WHERE adm_cd = ? ORDER BY metric", rs -> {
                items.put(rs.getString(1), (Double) rs.getObject(2));
            }, adm);
            Map<String, Object> score = jdbc.query("SELECT total, rank_in_sido FROM region_score WHERE adm_cd = ?",
                    rs -> rs.next() ? Map.<String, Object>of("total", rs.getDouble(1), "rank", rs.getInt(2)) : Map.of(),
                    adm);
            var trend = regionQueryService.trend(adm, 24);
            return new WatchedRegion(w.getId(), adm, trend.name(), w.getNote(), w.isInCompare(),
                    (Double) score.get("total"), (Integer) score.get("rank"), items, trend);
        }).toList();
    }

    private List<SavedSearchView> savedSearches() {
        return savedSearchRepository.findAll().stream().map(this::toView).toList();
    }

    private List<AlertRuleView> alertRules() {
        int searches = (int) savedSearchRepository.count();
        int regions = watchRepository.findByTargetTypeOrderByCreatedAtDesc(TargetType.REGION).size();
        int listings = watchRepository.findByTargetTypeOrderByCreatedAtDesc(TargetType.LISTING).size();
        return List.of(
                new AlertRuleView("NEW_LISTING", "새 매물", "저장한 검색 조건에 맞는 매물이 들어오면", searches),
                new AlertRuleView("REGION_TRADES", "관심 지역 실거래", "관심 지역에 새 연립다세대 매매 신고가 들어오면", regions),
                new AlertRuleView("SCORE_CHANGE", "동 점수 변화", "관심 지역 합산 점수가 30점 이상 바뀌면", regions),
                new AlertRuleView("VERDICT_CHANGE", "판정 변화", "관심 빌라의 판정(매수 검토/조건부/보류)이 바뀌면", listings),
                new AlertRuleView("RULE_RECHECK", "규정 재확인", "규정의 마지막 확인일이 6개월을 넘으면", 1));
    }

    private SavedSearchView toView(SavedSearch s) {
        return new SavedSearchView(s.getId(), s.getName(), json.read(s.getCriteria(), SearchCriteria.class),
                s.getCreatedAt());
    }
}
