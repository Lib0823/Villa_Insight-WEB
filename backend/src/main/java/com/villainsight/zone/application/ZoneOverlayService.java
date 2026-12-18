package com.villainsight.zone.application;

import com.villainsight.common.config.AppProperties;
import com.villainsight.zone.api.ZoneDtos.Catalog;
import com.villainsight.zone.api.ZoneDtos.GroupView;
import com.villainsight.zone.api.ZoneDtos.LayerView;
import com.villainsight.zone.api.ZoneDtos.ZoneHit;
import com.villainsight.zone.domain.ZoneGroup;
import com.villainsight.zone.domain.ZoneLayer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 지도 구역 레이어. 세 곳의 데이터를 레이어 코드 하나로 맞춰 내보낸다.
 * <ul>
 *   <li>redevelopment_zone: 정비사업 4종 + 토지거래허가(land_permit) 테두리</li>
 *   <li>planning_zone: 용도지역·지구단위계획·건축 제한·재해 (브이월드)</li>
 *   <li>supply_project: 신규 입주 예정(점)</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ZoneOverlayService {

    /** 시·도 안의 구역만 고르는 조건. 행정동 경계와 겹치면 포함한다. */
    private static final String IN_SIDO = "EXISTS (SELECT 1 FROM region r WHERE r.sido_cd = ? AND ST_Intersects(r.geom, %s))";

    private final JdbcTemplate jdbc;
    private final AppProperties properties;

    public Catalog catalog(String sidoCd) {
        Map<ZoneLayer, Integer> counts = counts(sidoCd);
        List<GroupView> groups = new ArrayList<>();
        for (ZoneGroup group : ZoneGroup.values()) {
            List<LayerView> layers = Arrays.stream(ZoneLayer.values())
                    .filter(l -> l.group() == group)
                    .map(l -> new LayerView(l.name(), l.label(), l.color(), l.style().name(), l.meaning(),
                            counts.getOrDefault(l, 0)))
                    .toList();
            groups.add(new GroupView(group.name(), group.label(), group.meaning(), group.defaultVisible(), layers));
        }
        boolean sample = properties.isSampleMode();
        String source = sample
                ? "샘플 데이터(실제 구역과 다름). 키를 넣고 live 모드로 바꾸면 브이월드·공공데이터로 교체됩니다."
                : "브이월드 용도지역·지구(국토교통부), 정비구역·신규 공급은 적재한 데이터 기준";
        return new Catalog(sample, source, groups);
    }

    /** 요청한 레이어의 구역을 GeoJSON FeatureCollection 문자열로. */
    public String features(String sidoCd, Collection<ZoneLayer> layers) {
        List<String> parts = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        List<ZoneLayer> redevelopment = layers.stream().filter(l -> l.group() == ZoneGroup.REDEVELOPMENT).toList();
        if (!redevelopment.isEmpty()) {
            parts.add("""
                    SELECT json_build_object('type', 'Feature', 'id', 'zone-' || z.id,
                      'properties', json_build_object('layer', %s, 'name', z.name, 'stage', z.stage,
                        'rightsBaseDate', z.rights_base_date, 'landPermit', z.land_permit,
                        'landPermitUntil', z.land_permit_until, 'approx', z.approx_geom, 'location', z.location),
                      'geometry', ST_AsGeoJSON(z.geom, 6)::json) AS f
                    FROM redevelopment_zone z
                    WHERE %s IN (%s) AND %s
                    """.formatted(zoneTypeCase(), zoneTypeCase(), inList(redevelopment), IN_SIDO.formatted("z.geom")));
            args.add(sidoCd);
        }
        if (layers.contains(ZoneLayer.LAND_PERMIT)) {
            parts.add("""
                    SELECT json_build_object('type', 'Feature', 'id', 'permit-' || z.id,
                      'properties', json_build_object('layer', 'LAND_PERMIT', 'name', z.name || ' 사업구역',
                        'landPermitUntil', z.land_permit_until),
                      'geometry', ST_AsGeoJSON(z.geom, 6)::json) AS f
                    FROM redevelopment_zone z
                    WHERE z.land_permit AND %s
                    """.formatted(IN_SIDO.formatted("z.geom")));
            args.add(sidoCd);
        }
        List<ZoneLayer> planning = layers.stream().filter(ZoneLayer::isPlanningZone).toList();
        if (!planning.isEmpty()) {
            parts.add("""
                    SELECT json_build_object('type', 'Feature', 'id', 'plan-' || p.id,
                      'properties', json_build_object('layer', p.layer, 'name', p.name, 'attrs', p.attrs),
                      'geometry', ST_AsGeoJSON(ST_SimplifyPreserveTopology(p.geom, 0.00003), 6)::json) AS f
                    FROM planning_zone p
                    WHERE p.layer IN (%s) AND %s
                    """.formatted(inList(planning), IN_SIDO.formatted("p.geom")));
            args.add(sidoCd);
        }
        if (layers.contains(ZoneLayer.NEW_SUPPLY)) {
            parts.add("""
                    SELECT json_build_object('type', 'Feature', 'id', 'supply-' || s.id,
                      'properties', json_build_object('layer', 'NEW_SUPPLY', 'name', s.name,
                        'households', s.households, 'moveInYm', s.move_in_ym),
                      'geometry', ST_AsGeoJSON(s.geom, 6)::json) AS f
                    FROM supply_project s
                    WHERE s.move_in_ym >= to_char(now(), 'YYYYMM') AND %s
                    """.formatted(IN_SIDO.formatted("s.geom")));
            args.add(sidoCd);
        }
        if (parts.isEmpty()) {
            return "{\"type\":\"FeatureCollection\",\"features\":[]}";
        }
        String union = String.join(" UNION ALL ", parts);
        return jdbc.queryForObject("""
                SELECT json_build_object('type', 'FeatureCollection', 'features',
                  coalesce((SELECT json_agg(f) FROM (%s) u), '[]'::json))::text
                """.formatted(union), String.class, args.toArray());
    }

    /** 행정동과 겹치는 구역(동 면적의 0.5% 미만으로 스치는 것은 뺀다). 겹치는 비율이 큰 순. */
    public List<ZoneHit> zonesInRegion(String admCd) {
        return jdbc.query("""
                WITH d AS (SELECT geom, ST_Area(geom::geography) AS area FROM region WHERE adm_cd = ?),
                hits AS (
                  SELECT %s AS layer, z.name, z.stage, z.rights_base_date::text AS rights, z.approx_geom AS approx, z.geom
                  FROM redevelopment_zone z
                  UNION ALL
                  SELECT 'LAND_PERMIT', z.name || ' 사업구역',
                    CASE WHEN z.land_permit_until IS NULL THEN NULL ELSE '지정 ' || z.land_permit_until::text || '까지' END,
                    NULL, z.approx_geom, z.geom
                  FROM redevelopment_zone z WHERE z.land_permit
                  UNION ALL
                  SELECT p.layer, p.name, NULL, NULL, FALSE, p.geom FROM planning_zone p
                )
                SELECT h.layer, h.name, h.stage, h.rights, h.approx,
                  ST_Area(ST_Intersection(h.geom, d.geom)::geography) / nullif(d.area, 0) * 100 AS share
                FROM hits h, d
                WHERE h.geom && d.geom AND ST_Intersects(h.geom, d.geom)
                """.formatted(zoneTypeCase()), (rs, i) -> {
                    ZoneLayer layer = ZoneLayer.parse(rs.getString("layer")).orElse(ZoneLayer.OTHER_ZONING);
                    return new ZoneHit(layer.name(), layer.label(), layer.group().label(), layer.color(),
                            rs.getString("name"), layer.meaning(), rs.getString("stage"), rs.getString("rights"),
                            Math.round(rs.getDouble("share") * 10) / 10.0, rs.getBoolean("approx"));
                }, admCd).stream()
                .filter(h -> h.sharePercent() >= 0.5)
                .sorted((a, b) -> Double.compare(b.sharePercent(), a.sharePercent()))
                .toList();
    }

    private Map<ZoneLayer, Integer> counts(String sidoCd) {
        Map<ZoneLayer, Integer> counts = new EnumMap<>(ZoneLayer.class);
        jdbc.query("""
                SELECT %s AS layer, count(*) FROM redevelopment_zone z WHERE %s GROUP BY 1
                UNION ALL
                SELECT 'LAND_PERMIT', count(*) FROM redevelopment_zone z WHERE z.land_permit AND %s
                UNION ALL
                SELECT p.layer, count(*) FROM planning_zone p WHERE %s GROUP BY 1
                UNION ALL
                SELECT 'NEW_SUPPLY', count(*) FROM supply_project s
                WHERE s.move_in_ym >= to_char(now(), 'YYYYMM') AND %s
                """.formatted(zoneTypeCase(), IN_SIDO.formatted("z.geom"), IN_SIDO.formatted("z.geom"),
                        IN_SIDO.formatted("p.geom"), IN_SIDO.formatted("s.geom")),
                rs -> {
                    int count = rs.getInt(2);
                    ZoneLayer.parse(rs.getString(1)).ifPresent(l -> counts.merge(l, count, Integer::sum));
                }, sidoCd, sidoCd, sidoCd, sidoCd);
        return counts;
    }

    /** zone_type(한글) → 레이어 코드 SQL. 매핑은 ZoneLayer.fromZoneType 과 같다. */
    private static String zoneTypeCase() {
        String whens = Arrays.stream(ZoneLayer.values())
                .filter(l -> l.group() == ZoneGroup.REDEVELOPMENT)
                .map(l -> "WHEN '" + l.label() + "' THEN '" + l.name() + "'")
                .collect(Collectors.joining(" "));
        return "(CASE z.zone_type " + whens + " ELSE '" + ZoneLayer.REDEVELOPMENT.name() + "' END)";
    }

    /** enum 이름만 들어가므로 문자열로 붙여도 안전하다. */
    private static String inList(Collection<ZoneLayer> layers) {
        return layers.stream().map(l -> "'" + l.name() + "'").collect(Collectors.joining(","));
    }
}
