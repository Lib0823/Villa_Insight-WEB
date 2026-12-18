package com.villainsight.zone.api;

import java.util.List;

/** 구역 레이어 API 응답. */
public final class ZoneDtos {

    private ZoneDtos() {
    }

    public record LayerView(String code, String label, String color, String style, String meaning, int count) {
    }

    public record GroupView(String code, String label, String meaning, boolean defaultVisible, List<LayerView> layers) {
    }

    /** 한 행정동과 겹치는 구역. sharePercent 는 동 면적 중 겹치는 비율. */
    public record ZoneHit(String layer, String label, String group, String color, String name, String meaning,
                          String stage, String rightsBaseDate, double sharePercent, boolean approx) {
    }

    /**
     * 빌라 투자에 걸리는 고시·공고. effectiveUntil 은 토지거래허가 지정 만료일, baseDate 는 권리산정기준일.
     * zoneNames 는 이 고시와 이어진 정비구역 이름.
     */
    public record NoticeView(long id, String category, String categoryLabel, String title, String summary,
                             String organ, String publishedOn, String effectiveFrom, String effectiveUntil,
                             String baseDate, String url, String source, List<String> zoneNames) {
    }

    /** 데이터 출처 안내. sample 모드면 화면에 '샘플' 표시를 한다. */
    public record Catalog(boolean sample, String source, List<GroupView> groups) {
    }
}
