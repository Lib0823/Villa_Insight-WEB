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
                          String stage, String rightsBaseDate, double sharePercent) {
    }

    /** 데이터 출처 안내. sample 모드면 화면에 '샘플' 표시를 한다. */
    public record Catalog(boolean sample, String source, List<GroupView> groups) {
    }
}
