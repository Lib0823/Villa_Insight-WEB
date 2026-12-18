package com.villainsight.score.domain;

/**
 * 동 점수 11개 항목. 각 항목은 같은 시·도 안 행정동 사이 백분위(0~100)로 바뀐다.
 * higherIsBetter=false 이면 100에서 뺀다. tradeBased 항목은 12개월 표본이 5건 미만이면 '표본 부족'.
 */
public enum Metric {
    PUBLIC_PRICE_RATIO(MetricGroup.PRICE, "공시가 배수", "배", false, true,
            "최근 12개월 매매 중위값 ÷ 공시가"),
    APT_GAP(MetricGroup.PRICE, "아파트 갭", "", false, true,
            "빌라 ㎡당 매매가 ÷ 같은 동 아파트 ㎡당 매매가"),
    SPREAD_ROOM(MetricGroup.PRICE, "확산 여지", "%", true, true,
            "인접 동 대비 가격 격차"),
    RENT_LEVEL(MetricGroup.RENTAL, "월세 수준", "만원/㎡", true, true,
            "보증금을 전환한 ㎡당 환산 월세"),
    RENT_YIELD(MetricGroup.RENTAL, "월세수익률", "%", true, true,
            "연 환산 월세 ÷ 매매가"),
    POPULATION(MetricGroup.RENTAL, "인구·세대", "", true, false,
            "12개월 세대 증감률 + 순유입률 + 1인 가구 비율 가산"),
    BUS_ROUTES(MetricGroup.LOCATION, "버스 노선", "개", true, false,
            "반경 500m 정류장 경유 노선 수"),
    SUBWAY_WALK(MetricGroup.LOCATION, "지하철", "분", false, false,
            "가장 가까운 역까지 도보 시간(직선거리 × 1.3)"),
    MART_PRICE(MetricGroup.LOCATION, "마트 물가", "", true, false,
            "근처 대형마트 공통 품목 가격지수"),
    TRADE_ACTIVITY(MetricGroup.SUPPLY, "거래 활발도", "건/천세대", true, false,
            "세대 천 곳당 연간 빌라 매매 건수"),
    NEW_SUPPLY(MetricGroup.SUPPLY, "신규 공급", "세대", false, false,
            "반경 1km 2년 내 입주 예정 세대");

    public static final int MIN_SAMPLE = 5;

    private final MetricGroup group;
    private final String label;
    private final String unit;
    private final boolean higherIsBetter;
    private final boolean tradeBased;
    private final String formula;

    Metric(MetricGroup group, String label, String unit, boolean higherIsBetter, boolean tradeBased, String formula) {
        this.group = group;
        this.label = label;
        this.unit = unit;
        this.higherIsBetter = higherIsBetter;
        this.tradeBased = tradeBased;
        this.formula = formula;
    }

    public MetricGroup group() {
        return group;
    }

    public String label() {
        return label;
    }

    public String unit() {
        return unit;
    }

    public boolean higherIsBetter() {
        return higherIsBetter;
    }

    public boolean tradeBased() {
        return tradeBased;
    }

    public String formula() {
        return formula;
    }
}
