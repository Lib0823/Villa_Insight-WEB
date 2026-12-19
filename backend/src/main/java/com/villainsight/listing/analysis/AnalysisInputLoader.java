package com.villainsight.listing.analysis;

import com.villainsight.common.config.AppProperties;
import com.villainsight.common.json.Json;
import com.villainsight.listing.analysis.AnalysisInputs.BuildingFacts;
import com.villainsight.listing.analysis.AnalysisInputs.BuildingMarket;
import com.villainsight.listing.analysis.AnalysisInputs.ZoneFacts;
import com.villainsight.listing.domain.Listing;
import com.villainsight.rule.application.RegulatedAreaService;
import com.villainsight.rule.domain.RegulatedArea;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;

/** 매물 한 건에 필요한 사실(건축물대장, 공시가, 주변 시세, 정비구역)을 DB에서 모은다. */
@Component
@RequiredArgsConstructor
public class AnalysisInputLoader {

    private static final int NEARBY_METERS = 300;

    private final JdbcTemplate jdbc;
    private final RegulatedAreaService regulatedAreaService;
    private final AppProperties properties;
    private final Json json;
    private final com.villainsight.building.BuildingRegisterClient buildingRegister;

    public AnalysisInputs load(Listing l, Long priceOverride) {
        if (l.getExclusiveArea() == null) {
            throw new IllegalArgumentException("전용면적이 없는 매물은 분석할 수 없습니다");
        }
        long price = priceOverride != null ? priceOverride : l.getAskingPrice() == null ? 0 : l.getAskingPrice();
        if (price <= 0) {
            throw new IllegalArgumentException("가격이 없는 매물은 분석할 수 없습니다");
        }
        double area = l.getExclusiveArea().doubleValue();
        BuildingFacts building = building(l);
        Map<String, Object> dong = dongMarket(l.getAdmCd());
        Double dongPpm2 = (Double) dong.get("villa_ppm2");
        OfficialPrice op = officialPrice(l, area);
        Long official = op == null ? null : op.price();
        boolean estimated = false;
        if (official == null) {
            Double medianRatio = l.getAdmCd() == null ? null : jdbc.query(
                    "SELECT median_price_ratio FROM region_stat WHERE adm_cd = ?",
                    rs -> rs.next() ? (Double) rs.getObject(1) : null, l.getAdmCd());
            if (medianRatio != null && dongPpm2 != null) {
                official = Math.round(dongPpm2 * area / medianRatio);
                estimated = true;
            }
        }
        RegulatedArea ra = regulatedAreaService.of(l.getSggCd());
        Double jeonseDepositPpm2 = (Double) dong.get("jeonse_ppm2");
        return AnalysisInputs.builder()
                .askingPrice(price)
                .area(area)
                .floor(l.getFloor())
                .buildYear(l.getBuildYear())
                .building(building)
                .officialPrice(official)
                .officialPriceEstimated(estimated)
                .nearbyMedianPpm2(nearbyMedian(l))
                .nearbyTradeCount(nearbyCount(l))
                .buildingMarket(buildingMarket(l))
                .dongMedianPpm2(dongPpm2)
                .dongOldBuildingPpm2((Double) dong.get("old_ppm2"))
                .dongJeonseRatio(jeonseDepositPpm2 == null || dongPpm2 == null ? null : jeonseDepositPpm2 / dongPpm2)
                .dongMonthlyRentPpm2((Double) dong.get("rent_ppm2"))
                .dongJeonseDepositPpm2(jeonseDepositPpm2)
                .dongAptPpm2((Double) dong.get("apt_ppm2"))
                .dongOfficetelPpm2((Double) dong.get("offi_ppm2"))
                .dongAnnualGrowth((Double) dong.get("growth"))
                .regionTotalScore((Double) dong.get("total"))
                .zone(zone(l))
                .adjustedArea(ra.adjusted())
                .sggName(ra.sggNm())
                .manualChecks(json.read(l.getManualChecks(), new TypeReference<Map<String, String>>() {
                }))
                .build();
    }

    record OfficialPrice(long price, int baseYear) {
    }

    private OfficialPrice officialPrice(Listing l, double area) {
        if (l.getJibun() == null || l.getUmdNm() == null) {
            return null;
        }
        List<OfficialPrice> rows = jdbc.query("""
                SELECT price, base_year FROM official_price
                WHERE sgg_cd = ? AND umd_nm = ? AND jibun = ? AND abs(exclusive_area - ?) < 1.5
                ORDER BY base_year DESC, abs(exclusive_area - ?) LIMIT 1
                """, (rs, i) -> new OfficialPrice(rs.getLong(1) / 10_000, rs.getInt(2)),
                l.getSggCd(), l.getUmdNm(), l.getJibun(), area, area);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private BuildingFacts building(Listing l) {
        if (l.getJibun() == null || l.getUmdNm() == null) {
            return null;
        }
        BuildingFacts found = buildingRow(l);
        if (found == null && buildingRegister.available()) {
            String address = l.getAddress() != null && !l.getAddress().isBlank() ? l.getAddress()
                    : jdbc.queryForList("SELECT sido_nm || ' ' || sgg_nm FROM region WHERE sgg_cd = ? LIMIT 1",
                            String.class, l.getSggCd()).stream().findFirst().orElse("") + " " + l.getUmdNm() + " " + l.getJibun();
            if (buildingRegister.fetchAndStore(address, l.getSggCd(), l.getUmdNm(), l.getJibun())) {
                found = buildingRow(l);
            }
        }
        return found;
    }

    private BuildingFacts buildingRow(Listing l) {
        List<BuildingFacts> rows = jdbc.query("""
                SELECT b.*, (SELECT coalesce(sum(o.exclusive_area), 0) FROM official_price o
                             WHERE o.sgg_cd = b.sgg_cd AND o.umd_nm = b.umd_nm AND o.jibun = b.jibun
                               AND o.base_year = (SELECT max(base_year) FROM official_price)) AS total_unit_area
                FROM building b WHERE b.sgg_cd = ? AND b.umd_nm = ? AND b.jibun = ?
                """, (rs, i) -> new BuildingFacts(rs.getString("name"), rs.getString("main_use"),
                rs.getDate("approval_date") == null ? null : rs.getDate("approval_date").toLocalDate(),
                rs.getInt("ground_floors"), rs.getInt("underground_floors"), rs.getInt("households"),
                rs.getInt("parking_spaces"), rs.getInt("elevators"), rs.getDouble("site_area"),
                rs.getDouble("total_unit_area"), rs.getDouble("slope_percent"), rs.getBoolean("flood_history")),
                l.getSggCd(), l.getUmdNm(), l.getJibun());
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private Map<String, Object> dongMarket(String admCd) {
        if (admCd == null) {
            return Map.of();
        }
        LocalDate from = LocalDate.now().minusMonths(12);
        int oldYear = LocalDate.now().getYear() - 10;
        return jdbc.queryForMap("""
                SELECT
                  (SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area) FROM real_trade
                    WHERE adm_cd = ? AND kind = 'VILLA_SALE' AND NOT cancelled AND deal_date >= ?) AS villa_ppm2,
                  (SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area) FROM real_trade
                    WHERE adm_cd = ? AND kind = 'VILLA_SALE' AND NOT cancelled AND deal_date >= ? AND build_year <= ?) AS old_ppm2,
                  (SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY deposit / exclusive_area) FROM real_trade
                    WHERE adm_cd = ? AND kind = 'VILLA_RENT' AND NOT cancelled AND deal_date >= ? AND monthly_rent = 0) AS jeonse_ppm2,
                  (SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY (monthly_rent + deposit * ? / 12.0) / exclusive_area)
                    FROM real_trade WHERE adm_cd = ? AND kind = 'VILLA_RENT' AND NOT cancelled AND deal_date >= ?
                    AND monthly_rent > 0) AS rent_ppm2,
                  (SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area) FROM real_trade
                    WHERE adm_cd = ? AND kind = 'APT_SALE' AND NOT cancelled AND deal_date >= ?) AS apt_ppm2,
                  (SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area) FROM real_trade
                    WHERE adm_cd = ? AND kind = 'OFFICETEL_SALE' AND NOT cancelled AND deal_date >= ?) AS offi_ppm2,
                  (SELECT price_change_12m FROM region_stat WHERE adm_cd = ?) AS growth,
                  (SELECT total FROM region_score WHERE adm_cd = ?) AS total
                """, admCd, Date.valueOf(from), admCd, Date.valueOf(from), oldYear, admCd, Date.valueOf(from),
                properties.analysis().rentConversionRate(), admCd, Date.valueOf(from), admCd, Date.valueOf(from),
                admCd, Date.valueOf(from), admCd, admCd);
    }

    private BuildingMarket buildingMarket(Listing l) {
        if (l.getJibun() == null || l.getUmdNm() == null) {
            return null;
        }
        LocalDate now = LocalDate.now();
        Map<String, Object> m = jdbc.queryForMap("""
                SELECT
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area)
                    FILTER (WHERE kind = 'VILLA_SALE' AND deal_date >= ?) AS sale_ppm2,
                  count(*) FILTER (WHERE kind = 'VILLA_SALE' AND deal_date >= ?) AS sale_n,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY deposit / exclusive_area)
                    FILTER (WHERE kind = 'VILLA_RENT' AND monthly_rent = 0 AND deal_date >= ?) AS jeonse_ppm2,
                  count(*) FILTER (WHERE kind = 'VILLA_RENT' AND monthly_rent = 0 AND deal_date >= ?) AS jeonse_n,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY (monthly_rent + deposit * ? / 12.0) / exclusive_area)
                    FILTER (WHERE kind = 'VILLA_RENT' AND monthly_rent > 0 AND deal_date >= ?) AS rent_ppm2,
                  count(*) FILTER (WHERE kind = 'VILLA_RENT' AND monthly_rent > 0 AND deal_date >= ?) AS rent_n,
                  max(deal_date) FILTER (WHERE kind = 'VILLA_SALE') AS last_sale
                FROM real_trade
                WHERE sgg_cd = ? AND umd_nm = ? AND jibun = ? AND NOT cancelled AND exclusive_area > 0
                """, Date.valueOf(now.minusYears(3)), Date.valueOf(now.minusYears(3)), Date.valueOf(now.minusYears(2)),
                Date.valueOf(now.minusYears(2)), properties.analysis().rentConversionRate(),
                Date.valueOf(now.minusYears(2)), Date.valueOf(now.minusYears(2)), l.getSggCd(), l.getUmdNm(),
                l.getJibun());
        int saleN = ((Number) m.get("sale_n")).intValue();
        int jeonseN = ((Number) m.get("jeonse_n")).intValue();
        int rentN = ((Number) m.get("rent_n")).intValue();
        if (saleN + jeonseN + rentN == 0 && m.get("last_sale") == null) {
            return null;
        }
        Object last = m.get("last_sale");
        return new BuildingMarket((Double) m.get("sale_ppm2"), saleN, (Double) m.get("jeonse_ppm2"), jeonseN,
                (Double) m.get("rent_ppm2"), rentN, last == null ? null : ((Date) last).toLocalDate());
    }

    private Double nearbyMedian(Listing l) {
        if (l.getLat() == null) {
            return null;
        }
        return jdbc.queryForObject("""
                SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY t.price / t.exclusive_area)
                FROM real_trade t JOIN parcel_point b ON b.sgg_cd = t.sgg_cd AND b.umd_nm = t.umd_nm AND b.jibun = t.jibun
                WHERE t.kind = 'VILLA_SALE' AND NOT t.cancelled AND t.deal_date >= ? AND b.found
                  AND ST_DWithin(ST_SetSRID(ST_MakePoint(b.lng, b.lat), 4326)::geography,
                                 ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?)
                """, Double.class, Date.valueOf(LocalDate.now().minusMonths(12)), l.getLng(), l.getLat(), NEARBY_METERS);
    }

    private int nearbyCount(Listing l) {
        if (l.getLat() == null) {
            return 0;
        }
        Integer n = jdbc.queryForObject("""
                SELECT count(*) FROM real_trade t
                JOIN parcel_point b ON b.sgg_cd = t.sgg_cd AND b.umd_nm = t.umd_nm AND b.jibun = t.jibun
                WHERE t.kind = 'VILLA_SALE' AND NOT t.cancelled AND t.deal_date >= ? AND b.found
                  AND ST_DWithin(ST_SetSRID(ST_MakePoint(b.lng, b.lat), 4326)::geography,
                                 ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?)
                """, Integer.class, Date.valueOf(LocalDate.now().minusMonths(12)), l.getLng(), l.getLat(), NEARBY_METERS);
        return n == null ? 0 : n;
    }

    private ZoneFacts zone(Listing l) {
        if (l.getLat() == null) {
            return null;
        }
        List<ZoneFacts> rows = jdbc.query("""
                SELECT name, zone_type, stage, rights_base_date FROM redevelopment_zone
                WHERE ST_Contains(geom, ST_SetSRID(ST_MakePoint(?, ?), 4326)) LIMIT 1
                """, (rs, i) -> new ZoneFacts(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getDate(4) == null ? null : rs.getDate(4).toLocalDate()), l.getLng(), l.getLat());
        return rows.isEmpty() ? null : rows.getFirst();
    }
}
