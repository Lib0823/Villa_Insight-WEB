package com.villainsight.zone.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 정비구역 원형 근사(approx_geom)를 브이월드 지구단위계획 경계(LT_C_UPISUQ161)로 바꾼다.
 * 서울시 정비구역 현황엔 경계가 없어 대표 지번에 면적만 한 원을 그렸는데, 재개발·재건축·재정비촉진 구역은
 * 같은 이름의 지구단위계획구역 경계가 있는 경우가 많다. 원 안쪽 점을 품은 정비 계열 경계 가운데 면적이 가장 비슷하고
 * 0.5~2배 안인 것만 쓴다(큰 촉진지구 전체를 작은 구역에 덮어씌우지 않도록).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ZoneBoundaryMatcher {

    static final String RENEWAL_NAME = "(재개발|재건축|정비|촉진)";

    @Transactional
    public int apply() {
        int updated = jdbc.update("""
                WITH cand AS (
                  SELECT z.id, p.geom,
                         row_number() OVER (PARTITION BY z.id ORDER BY abs(ln(
                           greatest(ST_Area(p.geom::geography), 1)
                           / coalesce(nullif(z.area_m2, 0), ST_Area(z.geom::geography))))) AS rn,
                         ST_Area(p.geom::geography) / coalesce(nullif(z.area_m2, 0), ST_Area(z.geom::geography)) AS ratio
                  FROM redevelopment_zone z
                  JOIN planning_zone p ON p.layer = 'DISTRICT_PLAN' AND p.name ~ ?
                   AND ST_Contains(p.geom, ST_PointOnSurface(z.geom))
                  WHERE z.approx_geom
                )
                UPDATE redevelopment_zone z SET geom = c.geom, approx_geom = false
                FROM cand c
                WHERE c.id = z.id AND c.rn = 1 AND c.ratio BETWEEN 0.5 AND 2
                """, RENEWAL_NAME);
        log.info("정비구역 실제 경계로 교체: {}건", updated);
        return updated;
    }

    private final JdbcTemplate jdbc;
}
