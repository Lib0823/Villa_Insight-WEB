package com.villainsight.watch.api.dto;

import com.villainsight.listing.analysis.VillaAnalysisService.AnalysisSummary;
import com.villainsight.region.api.dto.RegionDtos.RegionTrend;
import com.villainsight.watch.domain.SearchCriteria;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class WatchDtos {

    private WatchDtos() {
    }

    public record WatchCreate(@NotNull String targetType, @NotBlank String targetId, String note) {
    }

    public record WatchedListing(Long watchId, Long listingId, String title, Long askingPrice, String note,
                                 boolean inCompare, OffsetDateTime createdAt, AnalysisSummary summary) {
    }

    public record WatchedRegion(Long watchId, String admCd, String name, String note, boolean inCompare,
                                Double total, Integer rank, Map<String, Double> itemScores, RegionTrend trend) {
    }

    public record SavedSearchView(Long id, String name, SearchCriteria criteria, OffsetDateTime createdAt) {
    }

    public record SavedSearchCreate(@NotBlank String name, @NotNull SearchCriteria criteria) {
    }

    public record AlertView(Long id, String type, String title, String body, String link, boolean read,
                            OffsetDateTime createdAt) {
    }

    public record AlertRuleView(String type, String label, String description, int count) {
    }

    public record WatchOverview(long unreadAlerts, List<AlertView> alerts, List<WatchedListing> listings,
                                List<WatchedRegion> regions, List<SavedSearchView> savedSearches,
                                List<AlertRuleView> alertRules) {
    }
}
