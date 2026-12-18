package com.villainsight.region.api.dto;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/** 지역·지도 API 응답 모음. 캐시(Redis, JDK 직렬화)에 들어가는 타입은 Serializable. */
public final class RegionDtos {

    private RegionDtos() {
    }

    public record RegionSummary(String admCd, String admNm, String fullNm, String sggCd, String sggNm,
                                Double centerLat, Double centerLng) implements Serializable {
    }

    public record MapLayer(String code, String label, String description) implements Serializable {
    }

    public record MapValue(Double score, Double raw) implements Serializable {
    }

    public record MapValues(String layer, String label, String unit, double min, double max,
                            Map<String, MapValue> values) implements Serializable {
    }

    public record RegionStat(Long medianPrice, Double medianPriceRatio, Integer listingCount, Integer zoneCount,
                             Double priceChange12m, Integer population, Integer households, Double singleRatio) {
    }

    public record AreaSummary(String scope, String name, int regionCount, Long population, Double singleRatio,
                              Long medianPrice, Double medianPriceRatio, int listingCount, int zoneCount) {
    }

    public record TrendPoint(String ym, Double medianPpm2, int count) {
    }

    public record RegionTrend(String admCd, String name, List<TrendPoint> points) {
    }
}
