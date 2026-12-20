package com.villainsight.listing.application;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 한 동의 빌라 건물 목록. 일반 매물 호가는 받을 수 없어서, 최근 3년 연립다세대 매매 실거래가 있는 건물(같은 지번)을
 * 후보로 보여 준다. 건물별 매매 ㎡당 중위가, 최근 거래, 같은 건물 전세가율, 정비구역 안인지를 함께 낸다.
 * 전세가율은 같은 건물 매매·전세가 2건 이상씩 있을 때만 낸다(분석 화면의 건물 시세 기준과 같다).
 */
@Service
@RequiredArgsConstructor
public class DongVillaService {

    static final int MIN_DEALS_FOR_RATIO = 2;

    private final JdbcTemplate jdbc;

    public record DongVilla(String sggCd, String umdNm, String jibun, String buildingName, Integer buildYear,
                            int saleCount, double salePpm2, Long lastPrice, Double lastArea, Integer lastFloor,
                            LocalDate lastDealDate, Integer jeonseCount, Double jeonseRatio, boolean inRedevelopmentZone,
                            String zoneName, Double lat, Double lng, Long listingId) {
    }

    public List<DongVilla> villas(String admCd, int limit) {
        return jdbc.query("""
                WITH sale AS (
                  SELECT sgg_cd, umd_nm, jibun, max(building_name) AS building_name, max(build_year) AS build_year,
                         count(*) AS n,
                         percentile_cont(0.5) WITHIN GROUP (ORDER BY price::float8 / exclusive_area) AS ppm2
                  FROM real_trade
                  WHERE kind = 'VILLA_SALE' AND NOT cancelled AND adm_cd = ? AND jibun IS NOT NULL
                    AND price > 0 AND exclusive_area > 0 AND deal_date >= current_date - interval '3 years'
                  GROUP BY 1, 2, 3
                ), last AS (
                  SELECT DISTINCT ON (sgg_cd, umd_nm, jibun) sgg_cd, umd_nm, jibun, price, exclusive_area, floor,
                         deal_date
                  FROM real_trade
                  WHERE kind = 'VILLA_SALE' AND NOT cancelled AND adm_cd = ? AND jibun IS NOT NULL AND price > 0
                    AND deal_date >= current_date - interval '3 years'
                  ORDER BY sgg_cd, umd_nm, jibun, deal_date DESC
                ), rent AS (
                  SELECT r.sgg_cd, r.umd_nm, r.jibun, count(*) AS n,
                         percentile_cont(0.5) WITHIN GROUP (ORDER BY r.deposit::float8 / r.exclusive_area) AS ppm2
                  FROM real_trade r JOIN sale s USING (sgg_cd, umd_nm, jibun)
                  WHERE r.kind = 'VILLA_RENT' AND NOT r.cancelled AND coalesce(r.monthly_rent, 0) = 0
                    AND r.deposit > 0 AND r.exclusive_area > 0 AND r.deal_date >= current_date - interval '2 years'
                  GROUP BY 1, 2, 3
                )
                SELECT s.sgg_cd, s.umd_nm, s.jibun, s.building_name, s.build_year, s.n AS sale_n, s.ppm2,
                       l.price, l.exclusive_area, l.floor, l.deal_date, r.n AS rent_n,
                       CASE WHEN s.n >= ? AND r.n >= ? THEN r.ppm2 / s.ppm2 END AS jeonse_ratio,
                       p.lat, p.lng,
                       (SELECT z.name FROM redevelopment_zone z
                         WHERE p.found AND ST_Contains(z.geom, ST_SetSRID(ST_MakePoint(p.lng, p.lat), 4326))
                         LIMIT 1) AS zone_name,
                       (SELECT id FROM listing g WHERE g.source = 'BUILDING' AND g.status = 'ACTIVE'
                         AND g.external_id = s.sgg_cd || ':' || s.umd_nm || ':' || s.jibun LIMIT 1) AS listing_id
                FROM sale s
                JOIN last l USING (sgg_cd, umd_nm, jibun)
                LEFT JOIN rent r USING (sgg_cd, umd_nm, jibun)
                LEFT JOIN parcel_point p USING (sgg_cd, umd_nm, jibun)
                ORDER BY l.deal_date DESC
                LIMIT ?
                """, (rs, i) -> {
            String zone = rs.getString("zone_name");
            return new DongVilla(rs.getString("sgg_cd"), rs.getString("umd_nm"), rs.getString("jibun"),
                    rs.getString("building_name"), (Integer) rs.getObject("build_year"), rs.getInt("sale_n"),
                    rs.getDouble("ppm2"), (Long) rs.getObject("price"),
                    rs.getObject("exclusive_area") == null ? null : rs.getDouble("exclusive_area"),
                    (Integer) rs.getObject("floor"), rs.getObject("deal_date", LocalDate.class),
                    rs.getObject("rent_n") == null ? null : rs.getInt("rent_n"),
                    rs.getObject("jeonse_ratio") == null ? null : rs.getDouble("jeonse_ratio"),
                    zone != null, zone,
                    rs.getObject("lat") == null ? null : rs.getDouble("lat"),
                    rs.getObject("lng") == null ? null : rs.getDouble("lng"),
                    rs.getObject("listing_id") == null ? null : rs.getLong("listing_id"));
        }, admCd, admCd, MIN_DEALS_FOR_RATIO, MIN_DEALS_FOR_RATIO, limit);
    }
}
