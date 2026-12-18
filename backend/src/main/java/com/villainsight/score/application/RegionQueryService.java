package com.villainsight.score.application;

import com.villainsight.common.config.CacheConfig;
import com.villainsight.common.json.Json;
import com.villainsight.common.web.NotFoundException;
import com.villainsight.region.api.dto.RegionDtos.AreaSummary;
import com.villainsight.region.api.dto.RegionDtos.MapLayer;
import com.villainsight.region.api.dto.RegionDtos.MapValue;
import com.villainsight.region.api.dto.RegionDtos.MapValues;
import com.villainsight.region.api.dto.RegionDtos.RegionStat;
import com.villainsight.region.api.dto.RegionDtos.RegionSummary;
import com.villainsight.region.api.dto.RegionDtos.RegionTrend;
import com.villainsight.region.api.dto.RegionDtos.TrendPoint;
import com.villainsight.region.domain.Region;
import com.villainsight.region.domain.RegionRepository;
import com.villainsight.score.api.dto.ScoreDtos.GroupScore;
import com.villainsight.score.api.dto.ScoreDtos.ItemScore;
import com.villainsight.score.api.dto.ScoreDtos.ItemStatus;
import com.villainsight.score.api.dto.ScoreDtos.Recommendation;
import com.villainsight.score.api.dto.ScoreDtos.RegionDetail;
import com.villainsight.score.api.dto.ScoreDtos.RegionScore;
import com.villainsight.score.domain.Metric;
import com.villainsight.score.domain.MetricGroup;
import com.villainsight.score.domain.Penalty;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/** 지도·동 점수 카드·추천 순위 조회. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegionQueryService {

    /** 지도 색칠 기준은 5개로 제한한다. */
    public static final List<MapLayer> LAYERS = List.of(
            new MapLayer("TOTAL", "합산 점수", "11개 항목 백분위 합 − 감점 (최대 1100)"),
            new MapLayer("POPULATION", "인구·세대 증감", "세대 증감률 + 순유입률 + 1인 가구 비율"),
            new MapLayer("PUBLIC_PRICE_RATIO", "공시가 배수", "매매 중위값 ÷ 공시가, 낮을수록 좋음"),
            new MapLayer("NEW_SUPPLY", "매물 희소", "반경 1km 2년 내 입주 예정 세대, 적을수록 좋음"),
            new MapLayer("BUS_ROUTES", "버스 노선", "반경 500m 정류장 경유 노선 수"));

    private final JdbcTemplate jdbc;
    private final RegionRepository regionRepository;
    private final Json json;

    @Cacheable(cacheNames = CacheConfig.MAP_BOUNDARIES, key = "#sidoCd")
    public String boundariesGeoJson(String sidoCd) {
        return jdbc.queryForObject("""
                SELECT json_build_object('type', 'FeatureCollection', 'features', coalesce(json_agg(json_build_object(
                  'type', 'Feature',
                  'id', adm_cd,
                  'properties', json_build_object('admCd', adm_cd, 'admNm', adm_nm, 'sggNm', sgg_nm, 'fullNm', full_nm),
                  'geometry', ST_AsGeoJSON(ST_SimplifyPreserveTopology(geom, 0.00015), 6)::json)), '[]'::json))::text
                FROM region WHERE sido_cd = ?
                """, String.class, sidoCd);
    }

    @Cacheable(cacheNames = CacheConfig.MAP_SCORES, key = "#sidoCd + ':' + #layer")
    public MapValues mapValues(String sidoCd, String layer) {
        MapLayer mapLayer = LAYERS.stream().filter(l -> l.code().equals(layer)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("지원하지 않는 색칠 기준: " + layer));
        Map<String, MapValue> values = new LinkedHashMap<>();
        if (layer.equals("TOTAL")) {
            jdbc.query("""
                    SELECT s.adm_cd, s.total FROM region_score s JOIN region r ON r.adm_cd = s.adm_cd
                    WHERE r.sido_cd = ?
                    """, rs -> {
                        values.put(rs.getString(1), new MapValue(rs.getDouble(2), rs.getDouble(2)));
                    }, sidoCd);
            return new MapValues(layer, mapLayer.label(), "점", 0, 1100, values);
        }
        Metric metric = Metric.valueOf(layer);
        jdbc.query("""
                SELECT m.adm_cd, m.score, m.raw_value FROM region_metric m JOIN region r ON r.adm_cd = m.adm_cd
                WHERE r.sido_cd = ? AND m.metric = ? AND m.score IS NOT NULL
                """, rs -> {
                    values.put(rs.getString(1), new MapValue(rs.getDouble(2), (Double) rs.getObject(3)));
                }, sidoCd, metric.name());
        return new MapValues(layer, mapLayer.label(), metric.unit(), 0, 100, values);
    }

    public List<String> availableSidos() {
        return jdbc.queryForList("""
                SELECT DISTINCT r.sido_cd FROM region_score s JOIN region r ON r.adm_cd = s.adm_cd ORDER BY 1
                """, String.class);
    }

    public RegionDetail detail(String admCd) {
        Region region = regionRepository.findById(admCd)
                .orElseThrow(() -> new NotFoundException("행정동을 찾을 수 없습니다: " + admCd));
        Boolean adjusted = jdbc.query("SELECT adjusted FROM regulated_area WHERE sgg_cd = ?",
                rs -> rs.next() ? rs.getBoolean(1) : Boolean.FALSE, region.getSggCd());
        return new RegionDetail(toSummary(region), stat(admCd), score(region), Boolean.TRUE.equals(adjusted));
    }

    public List<Recommendation> recommendations(String sidoCd, String sggCd, int limit) {
        Map<String, List<String>> strengths = topStrengths(sidoCd);
        List<Recommendation> result = new ArrayList<>();
        jdbc.query("""
                SELECT s.*, r.full_nm, r.adm_nm, r.sgg_nm, st.median_price, st.median_price_ratio
                FROM region_score s JOIN region r ON r.adm_cd = s.adm_cd
                LEFT JOIN region_stat st ON st.adm_cd = s.adm_cd
                WHERE r.sido_cd = ? AND (CAST(? AS varchar) IS NULL OR r.sgg_cd = ?)
                ORDER BY s.total DESC LIMIT ?
                """, rs -> {
                    String adm = rs.getString("adm_cd");
                    result.add(new Recommendation(adm, rs.getString("full_nm"), rs.getString("adm_nm"),
                            rs.getString("sgg_nm"), rs.getDouble("total"), rs.getInt("rank_in_sido"),
                            rs.getDouble("price_group"), rs.getDouble("rental_group"), rs.getDouble("location_group"),
                            rs.getDouble("supply_group"), strengths.getOrDefault(adm, List.of()),
                            (Long) rs.getObject("median_price"), (Double) rs.getObject("median_price_ratio")));
                }, sidoCd, sggCd, sggCd, limit);
        return result;
    }

    public List<RegionSummary> search(String q, int limit) {
        if (q == null || q.isBlank()) {
            return List.of();
        }
        return regionRepository.searchByName(q.trim()).stream().limit(limit).map(this::toSummary).toList();
    }

    public List<RegionSummary> regionsInSgg(String sggCd) {
        return regionRepository.findBySggCd(sggCd).stream().map(this::toSummary).toList();
    }

    public AreaSummary areaSummary(String scope, String code) {
        String where = switch (scope) {
            case "sido" -> "r.sido_cd = ?";
            case "sgg" -> "r.sgg_cd = ?";
            case "dong" -> "r.adm_cd = ?";
            default -> throw new IllegalArgumentException("scope 는 sido, sgg, dong 중 하나");
        };
        String latest = jdbc.queryForObject("SELECT max(base_ym) FROM region_population", String.class);
        return jdbc.queryForObject("""
                SELECT min(r.sido_nm) AS sido_nm, min(r.sgg_nm) AS sgg_nm, min(r.adm_nm) AS adm_nm, count(*) AS n,
                  sum(p.population) AS population,
                  sum(p.single_households)::float / nullif(sum(p.households), 0) AS single_ratio,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY st.median_price) AS median_price,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY st.median_price_ratio) AS median_ratio,
                  coalesce(sum(st.listing_count), 0) AS listings,
                  -- 여러 동에 걸친 정비구역을 한 번만 세도록 구역 단위로 센다
                  (SELECT count(*) FROM redevelopment_zone z WHERE EXISTS (
                    SELECT 1 FROM region r WHERE %1$s AND ST_Intersects(r.geom, z.geom))) AS zones
                FROM region r
                LEFT JOIN region_population p ON p.adm_cd = r.adm_cd AND p.base_ym = ?
                LEFT JOIN region_stat st ON st.adm_cd = r.adm_cd
                WHERE %1$s
                """.formatted(where), (rs, i) -> {
                    String name = switch (scope) {
                        case "sido" -> rs.getString("sido_nm");
                        case "sgg" -> rs.getString("sido_nm") + " " + rs.getString("sgg_nm");
                        default -> rs.getString("sgg_nm") + " " + rs.getString("adm_nm");
                    };
                    Double median = (Double) rs.getObject("median_price");
                    return new AreaSummary(scope, name, rs.getInt("n"), (Long) rs.getObject("population"),
                            (Double) rs.getObject("single_ratio"), median == null ? null : Math.round(median),
                            (Double) rs.getObject("median_ratio"), rs.getInt("listings"), rs.getInt("zones"));
                }, code, latest, code);
    }

    public RegionTrend trend(String admCd, int months) {
        Region region = regionRepository.findById(admCd)
                .orElseThrow(() -> new NotFoundException("행정동을 찾을 수 없습니다: " + admCd));
        List<TrendPoint> points = jdbc.query("""
                SELECT to_char(deal_date, 'YYYY-MM') AS ym,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area) AS ppm2, count(*) AS n
                FROM real_trade
                WHERE adm_cd = ? AND kind = 'VILLA_SALE' AND NOT cancelled AND deal_date >= ?
                GROUP BY 1 ORDER BY 1
                """, (rs, i) -> new TrendPoint(rs.getString("ym"), rs.getDouble("ppm2"), rs.getInt("n")),
                admCd, Date.valueOf(LocalDate.now().minusMonths(months).withDayOfMonth(1)));
        return new RegionTrend(admCd, region.getSggNm() + " " + region.getAdmNm(), points);
    }

    /** 이 동의 동 점수(0~100 환산). 빌라 점수의 입지 항목에 쓴다. */
    public Double totalScore(String admCd) {
        List<Double> v = jdbc.queryForList("SELECT total FROM region_score WHERE adm_cd = ?", Double.class, admCd);
        return v.isEmpty() ? null : v.getFirst();
    }

    private RegionScore score(Region region) {
        Map<String, Object> row = jdbc.query("SELECT * FROM region_score WHERE adm_cd = ?",
                rs -> rs.next() ? Map.<String, Object>of(
                        "total", rs.getDouble("total"), "rank", rs.getInt("rank_in_sido"),
                        "price", rs.getDouble("price_group"), "rental", rs.getDouble("rental_group"),
                        "location", rs.getDouble("location_group"), "supply", rs.getDouble("supply_group"),
                        "penalties", rs.getString("penalty_reasons")) : null, region.getAdmCd());
        if (row == null) {
            return null;
        }
        Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM region_score s JOIN region r ON r.adm_cd = s.adm_cd WHERE r.sido_cd = ?
                """, Integer.class, region.getSidoCd());
        List<ItemScore> items = new ArrayList<>();
        Map<String, Object[]> metricRows = new HashMap<>();
        jdbc.query("SELECT metric, raw_value, sample_size, score FROM region_metric WHERE adm_cd = ?", rs -> {
            metricRows.put(rs.getString(1), new Object[] {rs.getObject(2), rs.getObject(3), rs.getObject(4)});
        }, region.getAdmCd());
        for (Metric m : Metric.values()) {
            Object[] r = metricRows.get(m.name());
            Double raw = r == null ? null : (Double) r[0];
            Integer n = r == null ? null : (Integer) r[1];
            Double score = r == null ? null : (Double) r[2];
            ItemStatus status = score != null ? ItemStatus.OK
                    : (raw != null && m.tradeBased()) || (n != null && n < Metric.MIN_SAMPLE) ? ItemStatus.SAMPLE_SHORTAGE
                    : ItemStatus.NO_DATA;
            items.add(new ItemScore(m.name(), m.label(), m.group().name(), m.formula(), raw, m.unit(), score, n,
                    status, m.higherIsBetter()));
        }
        List<GroupScore> groups = List.of(
                new GroupScore(MetricGroup.PRICE.name(), MetricGroup.PRICE.label(), (Double) row.get("price"), 300),
                new GroupScore(MetricGroup.RENTAL.name(), MetricGroup.RENTAL.label(), (Double) row.get("rental"), 300),
                new GroupScore(MetricGroup.LOCATION.name(), MetricGroup.LOCATION.label(), (Double) row.get("location"),
                        300),
                new GroupScore(MetricGroup.SUPPLY.name(), MetricGroup.SUPPLY.label(), (Double) row.get("supply"), 200));
        List<Penalty> penalties = json.read((String) row.get("penalties"), new TypeReference<List<Penalty>>() {
        });
        List<String> strengths = items.stream().filter(i -> i.score() != null)
                .sorted(Comparator.comparingDouble(ItemScore::score).reversed()).limit(3).map(ItemScore::label).toList();
        return new RegionScore((Double) row.get("total"), 1100, (Integer) row.get("rank"), count, groups, items,
                penalties, strengths);
    }

    private Map<String, List<String>> topStrengths(String sidoCd) {
        Map<String, List<String>> result = new HashMap<>();
        jdbc.query("""
                SELECT adm_cd, metric FROM (
                  SELECT m.adm_cd, m.metric, row_number() OVER (PARTITION BY m.adm_cd ORDER BY m.score DESC) AS rn
                  FROM region_metric m JOIN region r ON r.adm_cd = m.adm_cd
                  WHERE r.sido_cd = ? AND m.score IS NOT NULL) x
                WHERE rn <= 3 ORDER BY adm_cd, rn
                """, rs -> {
                    result.computeIfAbsent(rs.getString(1), k -> new ArrayList<>())
                            .add(Metric.valueOf(rs.getString(2)).label());
                }, sidoCd);
        return result;
    }

    private RegionStat stat(String admCd) {
        String latest = jdbc.queryForObject("SELECT max(base_ym) FROM region_population", String.class);
        return jdbc.query("""
                SELECT st.*, p.population, p.households, p.single_households
                FROM region r
                LEFT JOIN region_stat st ON st.adm_cd = r.adm_cd
                LEFT JOIN region_population p ON p.adm_cd = r.adm_cd AND p.base_ym = ?
                WHERE r.adm_cd = ?
                """, rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Integer households = (Integer) rs.getObject("households");
                    Integer single = (Integer) rs.getObject("single_households");
                    return new RegionStat((Long) rs.getObject("median_price"), (Double) rs.getObject("median_price_ratio"),
                            (Integer) rs.getObject("listing_count"), (Integer) rs.getObject("zone_count"),
                            (Double) rs.getObject("price_change_12m"), (Integer) rs.getObject("population"), households,
                            households == null || single == null || households == 0 ? null : single * 1.0 / households);
                }, latest, admCd);
    }

    private RegionSummary toSummary(Region r) {
        return new RegionSummary(r.getAdmCd(), r.getAdmNm(), r.getFullNm(), r.getSggCd(), r.getSggNm(),
                r.getCenterLat(), r.getCenterLng());
    }
}
