package com.villainsight.sample;

import com.villainsight.common.config.AppProperties;
import com.villainsight.zone.domain.ZoneLayer;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 샘플 모드의 규제·지정 구역. 행정동 경계를 바탕으로 결정적으로(같은 시드면 같은 결과) 만든다.
 * 실제 구역과 다르며, 화면이 어떻게 보이는지 확인하는 용도다.
 * <ul>
 *   <li>용도지역: 동 전체를 한 종으로(실제는 필지 단위)</li>
 *   <li>그 밖의 지구·구역: 동 안의 원형 영역</li>
 *   <li>토지거래허가: 서울시 방식대로 신속통합기획·모아타운 사업구역 전체, 초기 재개발 일부</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SampleZoneSeeder {

    /** 동마다 0~99 사이의 결정적 난수. salt 로 레이어마다 다른 값을 쓴다. */
    private static final String HASH = "(abs(hashtext(r.adm_cd || '%s' || ?::text)) %% 100)";
    private static final String SEOUL_CENTER = "ST_SetSRID(ST_MakePoint(126.978, 37.5665), 4326)";

    private final JdbcTemplate jdbc;
    private final AppProperties properties;

    public boolean isSeeded() {
        Integer n = jdbc.queryForObject("SELECT (SELECT count(*) FROM planning_zone WHERE source = 'SAMPLE') "
                + "* (SELECT count(*) FROM zone_notice WHERE source = 'SAMPLE')", Integer.class);
        return n != null && n > 0;
    }

    @Transactional
    public int seed() {
        jdbc.update("DELETE FROM planning_zone WHERE source = 'SAMPLE'");
        int n = seedZoning();
        n += seedCircles(ZoneLayer.DISTRICT_PLAN, "district", 9, 350, 400, "지구단위계획구역");
        n += seedCircles(ZoneLayer.DEV_PERMIT_LIMIT, "devlimit", 2, 180, 120, "개발행위허가제한지역");
        n += seedCircles(ZoneLayer.HEIGHT_DISTRICT, "height", 6, 450, 350, "고도지구");
        n += seedCircles(ZoneLayer.LANDSCAPE_DISTRICT, "landscape", 4, 350, 300, "경관지구");
        n += seedCircles(ZoneLayer.FIRE_DISTRICT, "fire", 5, 250, 200, "방화지구");
        n += seedCircles(ZoneLayer.URBAN_NATURE_PARK, "park", 5, 400, 350, "도시자연공원구역");
        n += seedCircles(ZoneLayer.DISASTER_RISK, "disaster", 3, 120, 120, "재해위험지구");
        n += seedGreenbelt();
        markLandPermits();
        n += seedNotices();
        log.info("샘플 규제·지정 구역·고시 {}건", n);
        return n;
    }

    private int seedZoning() {
        String hash = HASH.formatted("zoning");
        String layer = """
                CASE WHEN %1$s < 22 THEN 'RESIDENTIAL_1' WHEN %1$s < 70 THEN 'RESIDENTIAL_2'
                     WHEN %1$s < 88 THEN 'RESIDENTIAL_3' WHEN %1$s < 94 THEN 'SEMI_RESIDENTIAL'
                     ELSE 'OTHER_ZONING' END""".formatted(hash);
        long seed = properties.sample().seed();
        return jdbc.update("""
                INSERT INTO planning_zone (layer, name, source, source_id, geom)
                SELECT layer, r.adm_nm || ' ' || CASE layer
                    WHEN 'RESIDENTIAL_1' THEN '제1종일반주거지역' WHEN 'RESIDENTIAL_2' THEN '제2종일반주거지역'
                    WHEN 'RESIDENTIAL_3' THEN '제3종일반주거지역' WHEN 'SEMI_RESIDENTIAL' THEN '준주거지역'
                    ELSE '기타 용도지역' END,
                  'SAMPLE', 'zoning-' || r.adm_cd, r.geom
                FROM (SELECT r.*, %s AS layer FROM region r WHERE r.sido_cd = ANY(?)) r
                """.formatted(layer), ps -> {
                    int i = 1;
                    for (int k = 0; k < 4; k++) {
                        ps.setLong(i++, seed);
                    }
                    ps.setArray(i, ps.getConnection().createArrayOf("varchar", sidoCodes()));
                });
    }

    /** 동 hash 가 percent 미만인 곳에 반지름 radius~radius+spread m 원을 동 경계로 잘라 넣는다. */
    private int seedCircles(ZoneLayer layer, String salt, int percent, int radius, int spread, String label) {
        String hash = HASH.formatted(salt);
        long seed = properties.sample().seed();
        return jdbc.update("""
                INSERT INTO planning_zone (layer, name, source, source_id, geom)
                SELECT ?, r.adm_nm || ' ' || ?, 'SAMPLE', ? || '-' || r.adm_cd, ST_Multi(g)
                FROM (
                  SELECT r.*, ST_CollectionExtract(ST_Intersection(r.geom, ST_Buffer(
                    ST_SetSRID(ST_MakePoint(r.center_lng, r.center_lat), 4326)::geography,
                    ? + %1$s * ? / 100.0)::geometry), 3) AS g
                  FROM region r WHERE r.sido_cd = ANY(?) AND %1$s < ?
                ) r
                WHERE NOT ST_IsEmpty(g)
                """.formatted(hash), ps -> {
                    ps.setString(1, layer.name());
                    ps.setString(2, label);
                    ps.setString(3, salt);
                    ps.setInt(4, radius);
                    ps.setLong(5, seed);
                    ps.setInt(6, spread);
                    ps.setArray(7, ps.getConnection().createArrayOf("varchar", sidoCodes()));
                    ps.setLong(8, seed);
                    ps.setInt(9, percent);
                });
    }

    /** 도심에서 먼 동의 바깥쪽 가장자리에 개발제한구역. */
    private int seedGreenbelt() {
        String hash = HASH.formatted("greenbelt");
        long seed = properties.sample().seed();
        return jdbc.update("""
                INSERT INTO planning_zone (layer, name, source, source_id, geom)
                SELECT 'GREENBELT', r.adm_nm || ' 개발제한구역', 'SAMPLE', 'greenbelt-' || r.adm_cd, ST_Multi(g)
                FROM (
                  SELECT r.*, ST_CollectionExtract(ST_Intersection(r.geom, ST_Buffer(ST_ClosestPoint(
                    ST_Boundary(r.geom),
                    ST_Translate(ST_Centroid(r.geom), ST_X(ST_Centroid(r.geom)) - ST_X(%2$s),
                                 ST_Y(ST_Centroid(r.geom)) - ST_Y(%2$s)))::geography, 900)::geometry), 3) AS g
                  FROM region r
                  WHERE r.sido_cd = ANY(?) AND ST_Distance(ST_Centroid(r.geom), %2$s) > 0.12 AND %1$s < 40
                ) r
                WHERE NOT ST_IsEmpty(g)
                """.formatted(hash, SEOUL_CENTER), ps -> {
                    ps.setArray(1, ps.getConnection().createArrayOf("varchar", sidoCodes()));
                    ps.setLong(2, seed);
                });
    }

    /** 서울시는 신속통합기획 후보지·모아타운을 사업구역 전체 기준 토지거래허가구역으로 지정한다. */
    private void markLandPermits() {
        jdbc.update("""
                UPDATE redevelopment_zone SET
                  land_permit = zone_type IN ('신속통합기획', '모아타운')
                    OR (zone_type = '재개발' AND stage IN ('정비구역지정', '추진위원회')),
                  land_permit_until = CASE WHEN zone_type IN ('신속통합기획', '모아타운')
                    OR (zone_type = '재개발' AND stage IN ('정비구역지정', '추진위원회'))
                    THEN DATE '2027-08-30' END
                """);
    }

    /**
     * 샘플 고시: 구역마다 지정 고시 하나, 기준일이 있는 구역은 권리산정기준일 고시, 허가구역은 지정 공고 하나.
     * 제목에 [샘플] 을 붙이고 링크는 비워 둔다.
     */
    private int seedNotices() {
        jdbc.update("DELETE FROM zone_notice WHERE source = 'SAMPLE'");
        int n = jdbc.update("""
                INSERT INTO zone_notice (source, external_id, category, title, summary, organ, published_on, zone_ids)
                SELECT 'SAMPLE', 'designation-' || z.id, 'ZONE_DESIGNATION',
                  '[샘플] ' || z.name || ' 정비구역 지정 및 정비계획 결정 고시',
                  '샘플 데이터입니다. ' || z.name || '(' || z.zone_type || ')의 정비구역 지정 고시 예시입니다.',
                  '서울특별시', CURRENT_DATE - (abs(hashtext(z.name)) % 700), ARRAY[z.id]
                FROM redevelopment_zone z
                """);
        n += jdbc.update("""
                INSERT INTO zone_notice (source, external_id, category, title, summary, organ, published_on,
                  base_date, zone_ids)
                SELECT 'SAMPLE', 'rights-' || z.id, 'RIGHTS_BASE_DATE', '[샘플] ' || z.name || ' 권리산정기준일 고시',
                  '샘플 데이터입니다. 이 날 이후 쪼갠 지분은 분양권이 나오지 않을 수 있습니다.',
                  '서울특별시', z.rights_base_date, z.rights_base_date, ARRAY[z.id]
                FROM redevelopment_zone z WHERE z.rights_base_date IS NOT NULL
                """);
        n += jdbc.update("""
                INSERT INTO zone_notice (source, external_id, category, title, summary, organ, published_on,
                  effective_from, effective_until, zone_ids)
                SELECT 'SAMPLE', 'land-permit', 'LAND_PERMIT',
                  '[샘플] 신속통합기획·모아타운 사업구역 토지거래허가구역 지정 공고',
                  '샘플 데이터입니다. 지정기간 2026.8.31 ~ 2027.8.30. 주거용은 실거주 목적만 허가됩니다.',
                  '서울특별시', DATE '2026-08-25', DATE '2026-08-31', DATE '2027-08-30', array_agg(z.id)
                FROM redevelopment_zone z WHERE z.land_permit
                HAVING count(*) > 0
                """);
        return n;
    }

    private Object[] sidoCodes() {
        List<String> codes = properties.sample().sidoCodeList();
        return codes.toArray();
    }
}
