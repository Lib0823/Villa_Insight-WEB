package com.villainsight.chat.data;

import com.villainsight.common.config.AppProperties;
import com.villainsight.score.domain.Metric;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 채팅이 서비스 "전체" 데이터를 훑어보는 읽기 전용 질의. 화면 API 는 한 동·한 매물 단위라
 * "월세수익률 높은 동 10곳", "토지거래허가 걸린 구역 전부", "강서구 평균" 같은 질문은 여기서 답한다.
 * SQL 은 모두 고정 문장 + 바인딩 값이고, 정렬 열은 허용 목록에서만 고른다.
 */
@Component
public class ServiceDataQuery {

    static final int MAX_ROWS = 50;

    /** 정렬·필터에 쓸 수 있는 동 단위 값 → SQL 식. */
    private static final Map<String, String> REGION_FIELDS = new LinkedHashMap<>();

    static {
        REGION_FIELDS.put("total", "s.total");
        REGION_FIELDS.put("price_group", "s.price_group");
        REGION_FIELDS.put("rental_group", "s.rental_group");
        REGION_FIELDS.put("location_group", "s.location_group");
        REGION_FIELDS.put("supply_group", "s.supply_group");
        REGION_FIELDS.put("penalty", "s.penalty");
        REGION_FIELDS.put("median_price", "st.median_price");
        REGION_FIELDS.put("median_price_ratio", "st.median_price_ratio");
        REGION_FIELDS.put("price_change_12m", "st.price_change_12m");
        REGION_FIELDS.put("listing_count", "st.listing_count");
        REGION_FIELDS.put("zone_count", "st.zone_count");
    }

    private final JdbcTemplate jdbc;
    private final AppProperties properties;

    public ServiceDataQuery(JdbcTemplate jdbc, AppProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    /** 사용할 수 있는 정렬·필터 이름. 항목 값은 METRIC 이름(원값) 또는 METRIC_score(백분위). */
    public static List<String> regionFields() {
        List<String> all = new ArrayList<>(REGION_FIELDS.keySet());
        Arrays.stream(Metric.values()).forEach(m -> {
            all.add(m.name());
            all.add(m.name() + "_score");
        });
        return all;
    }

    /**
     * 서울 전체 행정동을 조건으로 거르고 정렬한다.
     *
     * @param district 구 이름 일부 또는 구 코드(생략 가능)
     * @param sortBy   {@link #regionFields()} 중 하나
     * @param filters  필드 → [min, max] (null 은 제한 없음)
     */
    public List<Map<String, Object>> queryRegions(String district, String sortBy, boolean ascending,
            Map<String, Double[]> filters, boolean excludePenalized, int limit) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE r.sido_cd = '11'");
        if (district != null && !district.isBlank()) {
            where.append(" AND (r.sgg_cd = ? OR r.sgg_nm LIKE ?)");
            args.add(district.trim());
            args.add("%" + district.trim() + "%");
        }
        if (excludePenalized) {
            where.append(" AND COALESCE(s.penalty, 0) = 0");
        }
        filters.forEach((field, range) -> {
            String expr = expression(field);
            if (range[0] != null) {
                where.append(" AND ").append(expr).append(" >= ?");
                args.add(range[0]);
            }
            if (range[1] != null) {
                where.append(" AND ").append(expr).append(" <= ?");
                args.add(range[1]);
            }
        });
        String sortExpr = expression(sortBy == null || sortBy.isBlank() ? "total" : sortBy);
        String metricCols = Arrays.stream(Metric.values())
                .map(m -> "MAX(CASE WHEN metric = '%s' THEN raw_value END) AS \"%s\", MAX(CASE WHEN metric = '%s' THEN score END) AS \"%s_score\""
                        .formatted(m.name(), m.name(), m.name(), m.name()))
                .reduce((a, b) -> a + ", " + b).orElse("");
        String sql = """
                WITH m AS (SELECT adm_cd, %s FROM region_metric GROUP BY adm_cd)
                SELECT r.adm_cd, r.sgg_nm, r.adm_nm, s.total, s.rank_in_sido, s.price_group, s.rental_group,
                       s.location_group, s.supply_group, s.penalty, st.median_price, st.median_price_ratio,
                       st.price_change_12m, st.listing_count, st.zone_count, %s AS sort_value
                FROM region r
                LEFT JOIN region_score s ON s.adm_cd = r.adm_cd
                LEFT JOIN region_stat st ON st.adm_cd = r.adm_cd
                LEFT JOIN m ON m.adm_cd = r.adm_cd
                %s AND %s IS NOT NULL
                ORDER BY %s %s
                LIMIT ?
                """.formatted(metricCols, sortExpr, where, sortExpr, sortExpr, ascending ? "ASC" : "DESC");
        args.add(clamp(limit));
        return jdbc.queryForList(sql, args.toArray()).stream().map(ServiceDataQuery::round).toList();
    }

    /** 구별 집계: 동 수, 평균 점수, 상위 100위 안 동 수, 중위가 평균, 정비구역·매물 수. */
    public List<Map<String, Object>> districtStats(String sortBy) {
        String order = switch (sortBy == null ? "" : sortBy) {
            case "median_price" -> "avg_median_price DESC NULLS LAST";
            case "top100" -> "top100 DESC";
            case "zones" -> "zones DESC";
            case "listings" -> "listings DESC";
            default -> "avg_total DESC NULLS LAST";
        };
        String sql = """
                SELECT r.sgg_cd, r.sgg_nm, COUNT(*) AS regions, ROUND(AVG(s.total)::numeric, 1) AS avg_total,
                       MAX(s.total) AS best_total,
                       COUNT(*) FILTER (WHERE s.rank_in_sido <= 100) AS top100,
                       COUNT(*) FILTER (WHERE s.penalty > 0) AS penalized,
                       ROUND(AVG(st.median_price)) AS avg_median_price,
                       ROUND(AVG(st.median_price_ratio)::numeric, 2) AS avg_public_price_ratio,
                       COALESCE(SUM(st.zone_count), 0) AS zones, COALESCE(SUM(st.listing_count), 0) AS listings,
                       ra.adjusted, ra.overheated, ra.land_permit
                FROM region r
                LEFT JOIN region_score s ON s.adm_cd = r.adm_cd
                LEFT JOIN region_stat st ON st.adm_cd = r.adm_cd
                LEFT JOIN regulated_area ra ON ra.sgg_cd = r.sgg_cd
                WHERE r.sido_cd = '11'
                GROUP BY r.sgg_cd, r.sgg_nm, ra.adjusted, ra.overheated, ra.land_permit
                ORDER BY %s
                """.formatted(order);
        return jdbc.queryForList(sql).stream().map(ServiceDataQuery::round).toList();
    }

    /**
     * 키워드 통합 검색(고시·공고, 정비구역, 매물, 규정, 지역 이름). 띄어쓰기로 나눈 단어가 모두 들어간 것만.
     *
     * @param kinds notices, zones, listings, rules, regions 중 고른 것(비우면 전부)
     */
    public Map<String, Object> search(String query, List<String> kinds, int limit) {
        List<String> terms = Arrays.stream(query == null ? new String[0] : query.trim().split("\\s+"))
                .filter(t -> !t.isBlank()).limit(5).toList();
        if (terms.isEmpty()) {
            throw new IllegalArgumentException("검색어가 필요합니다");
        }
        int n = clamp(limit);
        Map<String, Object> out = new LinkedHashMap<>();
        if (want(kinds, "notices")) {
            out.put("notices", like("""
                    SELECT n.category, n.title, LEFT(n.summary, 300) AS summary, n.organ, n.published_on,
                           n.effective_from, n.effective_until, n.base_date, n.url
                    FROM zone_notice n WHERE %s ORDER BY n.published_on DESC LIMIT ?""",
                    "coalesce(n.title,'') || ' ' || coalesce(n.summary,'') || ' ' || coalesce(n.organ,'')", terms, n));
        }
        if (want(kinds, "zones")) {
            out.put("zones", like("""
                    SELECT z.id, z.name, z.zone_type, z.stage, z.location, z.area_m2, z.rights_base_date,
                           z.land_permit, z.land_permit_until, z.source
                    FROM redevelopment_zone z WHERE %s ORDER BY z.updated_at DESC LIMIT ?""",
                    "z.name || ' ' || z.zone_type || ' ' || coalesce(z.location,'')", terms, n));
        }
        if (want(kinds, "listings")) {
            out.put("listings", like("""
                    SELECT l.id, l.source, l.title, l.address, l.building_name, l.exclusive_area, l.asking_price,
                           l.build_year, l.adm_cd, l.closes_at
                    FROM listing l WHERE l.status = 'ACTIVE' AND %s ORDER BY l.created_at DESC LIMIT ?""",
                    "l.title || ' ' || coalesce(l.address,'') || ' ' || coalesce(l.building_name,'') || ' ' || coalesce(l.umd_nm,'')",
                    terms, n));
        }
        if (want(kinds, "rules")) {
            out.put("rules", like("""
                    SELECT r.code, r.stage, r.title, LEFT(r.description, 300) AS description, r.legal_basis,
                           r.effective_from, r.last_verified
                    FROM rule r WHERE %s ORDER BY r.stage LIMIT ?""",
                    "r.title || ' ' || r.description || ' ' || coalesce(r.tags,'')", terms, n));
        }
        if (want(kinds, "regions")) {
            out.put("regions", like("""
                    SELECT r.adm_cd, r.full_nm, s.total, s.rank_in_sido
                    FROM region r LEFT JOIN region_score s ON s.adm_cd = r.adm_cd
                    WHERE r.sido_cd = '11' AND %s ORDER BY s.rank_in_sido NULLS LAST LIMIT ?""",
                    "r.full_nm", terms, n));
        }
        return out;
    }

    /** 어떤 데이터가 얼마나, 언제 기준으로 있는지. */
    public Map<String, Object> overview() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("dataMode", properties.isSampleMode() ? "SAMPLE (샘플 데이터, 실제와 다름)" : "LIVE (공공 API 수집)");
        out.put("regions", jdbc.queryForMap("""
                SELECT COUNT(*) AS seoul_regions, (SELECT COUNT(*) FROM region_score) AS scored,
                       (SELECT MAX(computed_at) FROM region_score) AS scored_at FROM region WHERE sido_cd = '11'"""));
        out.put("trades", jdbc.queryForMap("SELECT COUNT(*) AS trade_count, MIN(deal_date) AS first_deal, MAX(deal_date) AS last_deal FROM real_trade"));
        out.put("zones", jdbc.queryForList("""
                SELECT zone_type, COUNT(*) AS count, COUNT(*) FILTER (WHERE land_permit) AS land_permit
                FROM redevelopment_zone GROUP BY zone_type ORDER BY count DESC"""));
        out.put("planningZones", jdbc.queryForList("SELECT layer, COUNT(*) AS count FROM planning_zone GROUP BY layer ORDER BY layer"));
        out.put("notices", jdbc.queryForList("""
                SELECT category, COUNT(*) AS count, MAX(published_on) AS latest FROM zone_notice GROUP BY category ORDER BY count DESC"""));
        out.put("listings", jdbc.queryForList("SELECT source, COUNT(*) AS count FROM listing WHERE status = 'ACTIVE' GROUP BY source"));
        out.put("rules", jdbc.queryForMap("SELECT COUNT(*) AS count, MAX(last_verified) AS last_verified FROM rule"));
        out.put("lastIngest", jdbc.queryForList("""
                SELECT DISTINCT ON (job) job, status, finished_at FROM ingest_run ORDER BY job, started_at DESC"""));
        return out;
    }

    private List<Map<String, Object>> like(String template, String haystack, List<String> terms, int limit) {
        String cond = String.join(" AND ", terms.stream().map(t -> haystack + " ILIKE ?").toList());
        List<Object> args = new ArrayList<>(terms.stream().map(t -> (Object) ("%" + escapeLike(t) + "%")).toList());
        args.add(limit);
        return jdbc.queryForList(template.formatted(cond), args.toArray()).stream().map(ServiceDataQuery::round).toList();
    }

    static String expression(String field) {
        String f = field.trim();
        if (REGION_FIELDS.containsKey(f.toLowerCase(Locale.ROOT))) {
            return REGION_FIELDS.get(f.toLowerCase(Locale.ROOT));
        }
        String upper = f.toUpperCase(Locale.ROOT);
        boolean score = upper.endsWith("_SCORE");
        String metric = score ? upper.substring(0, upper.length() - 6) : upper;
        for (Metric m : Metric.values()) {
            if (m.name().equals(metric)) {
                return "m.\"" + m.name() + (score ? "_score" : "") + "\"";
            }
        }
        throw new IllegalArgumentException("알 수 없는 필드: " + field + " (가능: " + String.join(", ", regionFields()) + ")");
    }

    private static boolean want(List<String> kinds, String kind) {
        return kinds == null || kinds.isEmpty() || kinds.contains(kind);
    }

    private static int clamp(int limit) {
        return Math.max(1, Math.min(limit <= 0 ? 20 : limit, MAX_ROWS));
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** 소수 자리를 줄여 토큰을 아낀다. */
    private static Map<String, Object> round(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        row.forEach((k, v) -> {
            if (v == null) {
                return;
            }
            out.put(k, v instanceof Double d ? Math.round(d * 100) / 100.0 : v);
        });
        return out;
    }
}
