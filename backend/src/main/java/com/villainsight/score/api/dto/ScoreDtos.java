package com.villainsight.score.api.dto;

import com.villainsight.region.api.dto.RegionDtos.RegionStat;
import com.villainsight.region.api.dto.RegionDtos.RegionSummary;
import com.villainsight.score.domain.Penalty;
import java.util.List;

public final class ScoreDtos {

    private ScoreDtos() {
    }

    public enum ItemStatus {
        OK, SAMPLE_SHORTAGE, NO_DATA
    }

    public record ItemScore(String metric, String label, String group, String formula, Double raw, String unit,
                            Double score, Integer sampleSize, ItemStatus status, boolean higherIsBetter) {
    }

    public record GroupScore(String group, String label, Double score, int max) {
    }

    public record RegionScore(Double total, int max, Integer rankInSido, Integer regionCountInSido,
                              List<GroupScore> groups, List<ItemScore> items, List<Penalty> penalties,
                              List<String> strengths) {
    }

    public record RegionDetail(RegionSummary region, RegionStat stat, RegionScore score, boolean adjustedArea) {
    }

    public record Recommendation(String admCd, String fullNm, String admNm, String sggNm, Double total, Integer rank,
                                 Double priceGroup, Double rentalGroup, Double locationGroup, Double supplyGroup,
                                 List<String> strengths, Long medianPrice, Double medianPriceRatio) {
    }
}
