package com.villainsight.zone.domain;

/** 지도 레이어 묶음. 범례에서 그룹 단위로 켜고 끈다. */
public enum ZoneGroup {
    REDEVELOPMENT("정비사업", "재개발·재건축·모아타운·신속통합기획 구역. 권리산정기준일과 사업 단계를 꼭 확인", true),
    TRADE("거래 규제", "토지거래허가구역: 허가 없이는 매수 불가, 실거주 의무로 갭투자·임대 목적 매수 제한", false),
    ZONING("용도지역", "주거지역 종(1·2·3종, 준주거)에 따라 지을 수 있는 높이·밀도가 달라짐", false),
    PLAN("도시계획", "지구단위계획구역은 건물 용도·높이·배치를 따로 정함. 개발행위허가제한지역은 신축·증축이 막힘", false),
    BUILD_LIMIT("건축 제한", "고도·경관·방화지구, 개발제한구역, 도시자연공원구역은 신축·재건축 사업성을 낮춤", false),
    SAFETY("재해", "재해위험지구는 침수·붕괴 위험. 반지하·저층 빌라는 특히 주의", false),
    SUPPLY("신규 공급", "입주 예정 단지. 입주 시기 전후로 전월세 가격이 눌릴 수 있음", false);

    private final String label;
    private final String meaning;
    private final boolean defaultVisible;

    ZoneGroup(String label, String meaning, boolean defaultVisible) {
        this.label = label;
        this.meaning = meaning;
        this.defaultVisible = defaultVisible;
    }

    public String label() {
        return label;
    }

    public String meaning() {
        return meaning;
    }

    public boolean defaultVisible() {
        return defaultVisible;
    }
}
