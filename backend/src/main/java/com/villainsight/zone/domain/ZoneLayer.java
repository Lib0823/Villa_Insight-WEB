package com.villainsight.zone.domain;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 지도에 얹는 구역 종류. 색과 투자 의미, 실데이터 출처(브이월드 2D 데이터 API 서비스 ID)를 한곳에 둔다.
 * vworldId 가 null 이면 브이월드에서 받지 않는 레이어다(정비사업은 정비구역 테이블, 신규 공급은 공급 테이블).
 */
public enum ZoneLayer {
    REDEVELOPMENT(ZoneGroup.REDEVELOPMENT, "재개발", "#e4573f", Style.FILL, null,
            "노후 주거지 전체를 새로 짓는 사업. 입주권은 권리산정기준일 이전 소유분만"),
    RECONSTRUCTION(ZoneGroup.REDEVELOPMENT, "재건축", "#f29e1f", Style.FILL, null,
            "노후 공동주택을 다시 짓는 사업. 빌라는 소규모재건축·가로주택 여부 확인"),
    MOA_TOWN(ZoneGroup.REDEVELOPMENT, "모아타운", "#2e9e6b", Style.FILL, null,
            "저층 주거지를 묶어 정비. 대상지라도 내 빌라가 모아주택 사업구역에 드는지 따로 확인"),
    FAST_TRACK(ZoneGroup.REDEVELOPMENT, "신속통합기획", "#8b5cf6", Style.FILL, null,
            "서울시 재개발 지원 후보지. 정비구역 지정 전이라 탈락·지연 위험이 있음"),

    LAND_PERMIT(ZoneGroup.TRADE, "토지거래허가구역", "#d62f6f", Style.OUTLINE, null,
            "구청장 허가가 있어야 매수 가능. 주거용은 실거주 목적만 허가되어 갭투자 불가"),

    RESIDENTIAL_1(ZoneGroup.ZONING, "제1종일반주거지역", "#f7e9a0", Style.FILL, "LT_C_UQ111",
            "4층 이하 저층 위주. 재개발 시 종상향이 사업성의 관건"),
    RESIDENTIAL_2(ZoneGroup.ZONING, "제2종일반주거지역", "#f0c96a", Style.FILL, "LT_C_UQ111",
            "중층 주거. 서울 빌라 밀집지 대부분이 여기에 속함"),
    RESIDENTIAL_3(ZoneGroup.ZONING, "제3종일반주거지역", "#e09f4f", Style.FILL, "LT_C_UQ111",
            "고밀 개발 가능. 같은 조건이면 재건축 사업성이 좋음"),
    SEMI_RESIDENTIAL(ZoneGroup.ZONING, "준주거지역", "#d4775c", Style.FILL, "LT_C_UQ111",
            "주거·상업 혼합, 용적률이 높음. 역세권 개발과 함께 지정되는 경우가 많음"),
    OTHER_ZONING(ZoneGroup.ZONING, "기타 용도지역", "#c9ced6", Style.FILL, "LT_C_UQ111",
            "전용주거·상업·공업·녹지 등"),

    DISTRICT_PLAN(ZoneGroup.PLAN, "지구단위계획구역", "#3b82f6", Style.OUTLINE, "LT_C_UPISUQ161",
            "용도·높이·배치·도로를 별도 계획으로 정함. 고시문의 건축 기준을 확인"),
    DEV_PERMIT_LIMIT(ZoneGroup.PLAN, "개발행위허가제한지역", "#475569", Style.FILL, "LT_C_UPISUQ171",
            "일정 기간 신축·증축·토지 분할이 제한됨(지분 쪼개기 방지 등)"),

    HEIGHT_DISTRICT(ZoneGroup.BUILD_LIMIT, "고도지구", "#0e9aa7", Style.FILL, "LT_C_UQ123",
            "건물 최고 높이 제한. 재건축 시 층수가 묶임"),
    LANDSCAPE_DISTRICT(ZoneGroup.BUILD_LIMIT, "경관지구", "#65a30d", Style.FILL, "LT_C_UQ121",
            "경관 보호를 위한 높이·형태 제한"),
    FIRE_DISTRICT(ZoneGroup.BUILD_LIMIT, "방화지구", "#c2410c", Style.FILL, "LT_C_UQ124",
            "내화구조 의무 등 건축 기준 강화로 공사비가 오름"),
    GREENBELT(ZoneGroup.BUILD_LIMIT, "개발제한구역", "#3f6212", Style.FILL, "LT_C_UD801",
            "원칙적으로 개발 불가(그린벨트)"),
    URBAN_NATURE_PARK(ZoneGroup.BUILD_LIMIT, "도시자연공원구역", "#84cc16", Style.FILL, "LT_C_UQ162",
            "토지 이용과 건축이 크게 제한됨"),

    DISASTER_RISK(ZoneGroup.SAFETY, "재해위험지구", "#1d4ed8", Style.FILL, "LT_C_UP201",
            "침수·붕괴 등 재해 위험 지역. 반지하·저층은 보험·대출·임차 수요에 불리"),

    NEW_SUPPLY(ZoneGroup.SUPPLY, "신규 입주 예정", "#2f7de1", Style.POINT, null,
            "입주 예정 단지(점). 세대수와 입주 시기를 확인");

    /** 지도에 그리는 방식. FILL 은 면 채움, OUTLINE 은 점선 테두리, POINT 는 점. */
    public enum Style {
        FILL, OUTLINE, POINT
    }

    private final ZoneGroup group;
    private final String label;
    private final String color;
    private final Style style;
    private final String vworldId;
    private final String meaning;

    ZoneLayer(ZoneGroup group, String label, String color, Style style, String vworldId, String meaning) {
        this.group = group;
        this.label = label;
        this.color = color;
        this.style = style;
        this.vworldId = vworldId;
        this.meaning = meaning;
    }

    public ZoneGroup group() {
        return group;
    }

    public String label() {
        return label;
    }

    public String color() {
        return color;
    }

    public Style style() {
        return style;
    }

    public String vworldId() {
        return vworldId;
    }

    public String meaning() {
        return meaning;
    }

    /** 브이월드에서 받아 planning_zone 에 넣는 레이어. */
    public boolean isPlanningZone() {
        return vworldId != null;
    }

    public static List<ZoneLayer> planningLayers() {
        return Arrays.stream(values()).filter(ZoneLayer::isPlanningZone).toList();
    }

    /** 정비구역 테이블의 zone_type(한글) → 레이어. 모르는 종류는 재개발로 본다. */
    public static ZoneLayer fromZoneType(String zoneType) {
        return Arrays.stream(values())
                .filter(l -> l.group == ZoneGroup.REDEVELOPMENT && l.label.equals(zoneType))
                .findFirst().orElse(REDEVELOPMENT);
    }

    /** 용도지역명(브이월드 uname) → 용도지역 레이어. */
    public static ZoneLayer fromZoningName(String uname) {
        if (uname == null) {
            return OTHER_ZONING;
        }
        String n = uname.replace(" ", "");
        if (n.contains("제1종일반주거")) {
            return RESIDENTIAL_1;
        }
        if (n.contains("제2종일반주거")) {
            return RESIDENTIAL_2;
        }
        if (n.contains("제3종일반주거")) {
            return RESIDENTIAL_3;
        }
        if (n.contains("준주거")) {
            return SEMI_RESIDENTIAL;
        }
        return OTHER_ZONING;
    }

    public static Optional<ZoneLayer> parse(String code) {
        return Arrays.stream(values()).filter(l -> l.name().equals(code)).findFirst();
    }
}
