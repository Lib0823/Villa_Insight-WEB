package com.villainsight.chat.mcp;

import com.villainsight.chat.application.ServiceGuide;
import com.villainsight.chat.data.ServiceDataQuery;
import com.villainsight.listing.api.ListingController;
import com.villainsight.rule.api.RegulationController;
import com.villainsight.score.api.RegionController;
import com.villainsight.watch.api.WatchController;
import com.villainsight.zone.api.ZoneController;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 채팅이 서비스 데이터를 찾아보는 도구 목록. 화면이 부르는 API 와 같은 컨트롤러를 그대로 불러
 * 화면에 보이는 숫자와 채팅이 말하는 숫자가 같게 한다. 쓰기(저장·삭제·수집) 도구는 두지 않는다.
 */
@Component
public class VillaTools {

    private static final String SIDO = "11";

    private final Map<String, McpTool> tools = new LinkedHashMap<>();
    private final JsonMapper mapper;

    public VillaTools(JsonMapper mapper, RegionController regions, ZoneController zones, ListingController listings,
            WatchController watch, RegulationController regulations, ServiceDataQuery data) {
        this.mapper = mapper;
        // 전체 데이터 훑기: 동 하나가 아니라 서울 전체를 거르고, 모으고, 찾는다.
        add("get_data_overview", "서비스에 어떤 데이터가 얼마나 있는지(데이터 모드, 동·실거래·구역·고시·매물·규정 수, 기준일, 마지막 수집). "
                + "전체 데이터에 대한 질문이나 데이터가 최신인지 물을 때 먼저 쓴다.",
                schema(Map.of(), List.of()), a -> data.overview());
        add("query_regions", "서울 전체 행정동을 조건으로 거르고 정렬한다. 예: 월세수익률 높은 동, 공시가 배수 1.3 이하이면서 감점 없는 동, "
                + "강서구에서 입지 점수 높은 동. 필드: " + String.join(", ", ServiceDataQuery.regionFields())
                + " (항목 이름은 원값, _score 는 0~100 백분위. median_price 는 만원).",
                schema(Map.of(
                        "district", str("구 이름 또는 구 코드(생략하면 서울 전체)"),
                        "sortBy", str("정렬 필드, 기본 total"),
                        "ascending", bool("오름차순이면 true, 기본 false(높은 순)"),
                        "filters", filterSchema(),
                        "excludePenalized", bool("감점 받은 동 빼기"),
                        "limit", num("개수, 기본 20, 최대 50")), List.of()),
                a -> data.queryRegions(optText(a, "district"), optText(a, "sortBy"), a.path("ascending").asBoolean(false),
                        filters(a.path("filters")), a.path("excludePenalized").asBoolean(false), (int) number(a, "limit", 20)));
        add("district_stats", "구별 집계: 동 수, 평균·최고 점수, 서울 상위 100위 안 동 수, 감점 동 수, 평균 중위가·공시가 배수, "
                + "정비구역·매물 수, 조정대상·투기과열·토지거래허가 여부.",
                schema(Map.of("sortBy", str("avg_total | median_price | top100 | zones | listings")), List.of()),
                a -> data.districtStats(optText(a, "sortBy")));
        add("search_all", "키워드로 서비스 전체를 찾는다: 고시·공고(notices), 정비구역(zones), 매물(listings), 세금·규제 규정(rules), "
                + "지역 이름(regions). 띄어쓰기로 나눈 단어가 모두 들어간 것만 나온다. 예: '신림 토지거래허가', '권리산정기준일 봉천'.",
                schema(Map.of("query", str("검색어"), "kinds", arr("찾을 종류(비우면 전부): notices, zones, listings, rules, regions"),
                        "limit", num("종류별 개수, 기본 10")), List.of("query")),
                a -> {
                    List<String> kinds = new ArrayList<>();
                    a.path("kinds").forEach(k -> kinds.add(k.asString()));
                    return data.search(text(a, "query"), kinds, (int) number(a, "limit", 10));
                });
        add("search_regions", "지역 이름(구·동)으로 행정동을 찾는다. 행정동 코드(admCd)를 모를 때 먼저 쓴다.",
                schema(Map.of("q", str("검색어. 예: 관악구, 인헌동")), List.of("q")),
                a -> regions.search(text(a, "q"), 10));
        add("get_region", "행정동 상세: 추천 점수(합산·4그룹·11항목 원값과 점수), 서울 내 순위, 감점, 강점, 인구·가격 통계.",
                schema(Map.of("admCd", str("행정동 코드 10자리")), List.of("admCd")),
                a -> regions.detail(text(a, "admCd")));
        add("get_region_trend", "행정동 빌라 ㎡당 매매 중위가 월별 추이.",
                schema(Map.of("admCd", str("행정동 코드"), "months", num("개월 수, 기본 24")), List.of("admCd")),
                a -> regions.trend(text(a, "admCd"), (int) number(a, "months", 24)));
        add("get_region_zones", "행정동과 겹치는 규제·지정 구역(정비사업, 토지거래허가, 용도지역, 건축 제한 등)과 동 면적 대비 비율.",
                schema(Map.of("admCd", str("행정동 코드")), List.of("admCd")),
                a -> zones.zonesInRegion(text(a, "admCd")));
        add("get_region_notices", "행정동에 걸리는 서울시 고시·공고(토지거래허가 지정, 정비구역 지정, 권리산정기준일 등).",
                schema(Map.of("admCd", str("행정동 코드")), List.of("admCd")),
                a -> zones.regionNotices(text(a, "admCd"), 10));
        add("get_recent_notices", "서울시 최근 고시·공고 목록.",
                schema(Map.of("limit", num("개수, 기본 10")), List.of()),
                a -> zones.recentNotices((int) number(a, "limit", 10)));
        add("get_recommendations", "추천 점수 순위. sggCd(구 코드 5자리)를 주면 그 구 안에서만.",
                schema(Map.of("sggCd", str("구 코드 5자리, 생략하면 서울 전체"), "limit", num("개수, 기본 10")), List.of()),
                a -> regions.recommendations(SIDO, optText(a, "sggCd"), (int) number(a, "limit", 10)));
        add("get_area_summary", "서울 전체·구·동 단위 요약 통계(인구, 1인 가구, 빌라 중위가, 공시가 배수, 매물 수, 정비구역 수).",
                schema(Map.of("scope", str("sido | sgg | dong"), "code", str("시도 11, 구 코드 5자리, 동 코드 10자리")),
                        List.of("scope", "code")),
                a -> regions.summary(text(a, "scope"), text(a, "code")));
        add("compare_regions", "여러 행정동(최대 5곳)의 점수·통계를 한 번에 가져와 비교한다.",
                schema(Map.of("admCds", arr("행정동 코드 목록")), List.of("admCds")),
                a -> {
                    List<Object> out = new ArrayList<>();
                    a.path("admCds").forEach(n -> {
                        if (out.size() < 5) {
                            out.add(regions.detail(n.asString()));
                        }
                    });
                    return out;
                });
        add("list_listings", "매물 목록(온비드 공매, LH 공고, 직접 등록·클립). 동·구·최대 가격으로 거른다.",
                schema(Map.of("admCd", str("행정동 코드"), "sggCd", str("구 코드"), "maxPrice", num("최대 가격(만원)"),
                        "limit", num("개수, 기본 20")), List.of()),
                a -> listings.list(optText(a, "admCd"), optText(a, "sggCd"), null,
                        a.has("maxPrice") ? (long) number(a, "maxPrice", 0) : null, (int) number(a, "limit", 20)));
        add("get_listing_analysis", "매물 분석: 판정, 리스크 체크, 빌라 점수, 공시가 배수·적정 매수가, 6년 보유 시뮬레이션.",
                schema(Map.of("listingId", num("매물 id")), List.of("listingId")),
                a -> listings.analysis((long) number(a, "listingId", 0), null, null, null, null, null, null, null));
        add("get_watch_overview", "사용자가 관심 저장한 동·빌라, 저장한 검색 조건, 비교 목록.",
                schema(Map.of(), List.of()), a -> watch.overview());
        add("get_profile", "사용자 조건(보유 주택, 오피스텔 처분 계획, 매수 예산, 보유 계획, 생애최초, 소득).",
                schema(Map.of(), List.of()), a -> regulations.profile());
        add("get_regulation_report", "사용자 조건 기준 세금·대출·규제 요약(취득세, 중과 여부, 대출 한도, 부딪히는 계획).",
                schema(Map.of("sggCd", str("살 지역 구 코드, 생략하면 관악구"), "price", num("가정 매수가(만원)"),
                        "area", num("전용면적 ㎡, 기본 45")), List.of()),
                a -> regulations.report(optText(a, "sggCd"), a.has("price") ? (long) number(a, "price", 0) : null,
                        number(a, "area", 45)));
        add("search_rules", "세금·대출·규제 규정 카드 검색(제목·설명·태그).",
                schema(Map.of("q", str("검색어. 예: 취득세 중과, 오피스텔")), List.of()),
                a -> regulations.search(optText(a, "q")));
        add("get_score_guide", "점수 11개 항목 정의, 감점 규칙, 구역 레이어와 고시 종류의 뜻.",
                schema(Map.of(), List.of()), a -> ServiceGuide.scoring() + "\n" + ServiceGuide.zones());
    }

    public List<McpTool> all() {
        return List.copyOf(tools.values());
    }

    public List<String> names() {
        return List.copyOf(tools.keySet());
    }

    public McpTool get(String name) {
        return tools.get(name);
    }

    private void add(String name, String description, JsonNode schema, Function<JsonNode, Object> handler) {
        tools.put(name, new McpTool(name, description, schema, handler));
    }

    private JsonNode schema(Map<String, ObjectNode> props, List<String> required) {
        ObjectNode s = mapper.createObjectNode();
        s.put("type", "object");
        ObjectNode p = s.putObject("properties");
        props.forEach(p::set);
        var req = s.putArray("required");
        required.forEach(req::add);
        return s;
    }

    private ObjectNode str(String description) {
        ObjectNode n = mapper.createObjectNode();
        n.put("type", "string");
        n.put("description", description);
        return n;
    }

    private ObjectNode num(String description) {
        ObjectNode n = mapper.createObjectNode();
        n.put("type", "number");
        n.put("description", description);
        return n;
    }

    private ObjectNode bool(String description) {
        ObjectNode n = mapper.createObjectNode();
        n.put("type", "boolean");
        n.put("description", description);
        return n;
    }

    /** {"필드": {"min": 1, "max": 2}} */
    private ObjectNode filterSchema() {
        ObjectNode n = mapper.createObjectNode();
        n.put("type", "object");
        n.put("description", "필드별 범위. 예: {\"PUBLIC_PRICE_RATIO\": {\"max\": 1.3}, \"total\": {\"min\": 600}}");
        ObjectNode range = n.putObject("additionalProperties");
        range.put("type", "object");
        ObjectNode props = range.putObject("properties");
        props.putObject("min").put("type", "number");
        props.putObject("max").put("type", "number");
        return n;
    }

    private static Map<String, Double[]> filters(JsonNode node) {
        Map<String, Double[]> out = new LinkedHashMap<>();
        if (node.isObject()) {
            node.properties().forEach(e -> out.put(e.getKey(), new Double[] {
                    e.getValue().path("min").isNumber() ? e.getValue().path("min").asDouble() : null,
                    e.getValue().path("max").isNumber() ? e.getValue().path("max").asDouble() : null}));
        }
        return out;
    }

    private ObjectNode arr(String description) {
        ObjectNode n = mapper.createObjectNode();
        n.put("type", "array");
        n.putObject("items").put("type", "string");
        n.put("description", description);
        return n;
    }

    private static String text(JsonNode a, String field) {
        String v = a.path(field).asString("").trim();
        if (v.isEmpty()) {
            throw new IllegalArgumentException(field + " 가 필요합니다");
        }
        return v;
    }

    private static String optText(JsonNode a, String field) {
        String v = a.path(field).asString("").trim();
        return v.isEmpty() ? null : v;
    }

    private static double number(JsonNode a, String field, double fallback) {
        JsonNode n = a.path(field);
        if (n.isNumber()) {
            return n.asDouble();
        }
        try {
            return n.isMissingNode() || n.asString("").isBlank() ? fallback : Double.parseDouble(n.asString());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
