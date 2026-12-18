package com.villainsight.region.application;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 지도 위에 얹는 주요 구역 레이어. 행정동은 경계선만 그리고, 투자 판단에 영향이 큰 구역만 종류별로 묶어 보여준다.
 * <ul>
 *   <li>ZONE: 정비구역(재개발·재건축·모아타운·신속통합기획 등). category = zone_type</li>
 *   <li>SUPPLY: 입주 예정 신규 공급(점). category = '신규 입주 예정'</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class MapOverlayService {

    public static final String SUPPLY_CATEGORY = "신규 입주 예정";

    private final JdbcTemplate jdbc;

    public String overlaysGeoJson(String sidoCd) {
        return jdbc.queryForObject("""
                WITH zones AS (
                  SELECT json_build_object(
                    'type', 'Feature',
                    'id', 'zone-' || z.id,
                    'properties', json_build_object(
                      'kind', 'ZONE', 'category', z.zone_type, 'name', z.name, 'stage', z.stage,
                      'rightsBaseDate', z.rights_base_date),
                    'geometry', ST_AsGeoJSON(z.geom, 6)::json) AS f
                  FROM redevelopment_zone z
                  WHERE EXISTS (SELECT 1 FROM region r WHERE r.sido_cd = ? AND ST_Intersects(r.geom, z.geom))
                ), supply AS (
                  SELECT json_build_object(
                    'type', 'Feature',
                    'id', 'supply-' || p.id,
                    'properties', json_build_object(
                      'kind', 'SUPPLY', 'category', ?::text, 'name', p.name, 'households', p.households,
                      'moveInYm', p.move_in_ym),
                    'geometry', ST_AsGeoJSON(p.geom, 6)::json) AS f
                  FROM supply_project p
                  WHERE p.move_in_ym >= to_char(now(), 'YYYYMM')
                    AND EXISTS (SELECT 1 FROM region r WHERE r.sido_cd = ? AND ST_Intersects(r.geom, p.geom))
                )
                SELECT json_build_object('type', 'FeatureCollection', 'features',
                  coalesce((SELECT json_agg(f) FROM (SELECT f FROM zones UNION ALL SELECT f FROM supply) u), '[]'::json))::text
                """, String.class, sidoCd, SUPPLY_CATEGORY, sidoCd);
    }
}
