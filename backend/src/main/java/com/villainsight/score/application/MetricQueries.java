package com.villainsight.score.application;

import com.villainsight.common.config.AppProperties;
import com.villainsight.score.domain.Metric;
import com.villainsight.score.domain.MetricValue;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 11개 항목의 원값을 SQL로 한꺼번에 구한다. 기준은 최근 12개월.
 */
@Component
@RequiredArgsConstructor
public class MetricQueries {

    private final JdbcTemplate jdbc;
    private final AppProperties properties;

    /** 행정동별 실거래 요약: 빌라 매매 ㎡당 중위값, 건수 등. */
    public record TradeSummary(Double villaPpm2, int villaCount, Double villaPpm2Prev, Double aptPpm2, int aptCount,
                               Double rentPpm2, int rentCount, Double medianPrice) {
    }

    public Map<Metric, Map<String, MetricValue>> computeAll(Map<String, TradeSummary> trades,
                                                            Map<String, List<String>> neighbors) {
        Map<Metric, Map<String, MetricValue>> values = new EnumMap<>(Metric.class);
        values.put(Metric.PUBLIC_PRICE_RATIO, publicPriceRatio());
        Map<String, MetricValue> aptGap = new HashMap<>();
        Map<String, MetricValue> rentLevel = new HashMap<>();
        Map<String, MetricValue> rentYield = new HashMap<>();
        Map<String, MetricValue> spread = new HashMap<>();
        trades.forEach((adm, t) -> {
            if (t.villaPpm2() != null && t.aptPpm2() != null) {
                aptGap.put(adm, MetricValue.of(t.villaPpm2() / t.aptPpm2(), Math.min(t.villaCount(), t.aptCount())));
            }
            if (t.rentPpm2() != null) {
                rentLevel.put(adm, MetricValue.of(t.rentPpm2(), t.rentCount()));
                if (t.villaPpm2() != null) {
                    rentYield.put(adm, MetricValue.of(t.rentPpm2() * 12 / t.villaPpm2() * 100,
                            Math.min(t.rentCount(), t.villaCount())));
                }
            }
            if (t.villaPpm2() != null) {
                double neighborAvg = neighbors.getOrDefault(adm, List.of()).stream()
                        .map(trades::get)
                        .filter(n -> n != null && n.villaPpm2() != null && n.villaCount() >= Metric.MIN_SAMPLE)
                        .mapToDouble(TradeSummary::villaPpm2).average().orElse(Double.NaN);
                if (!Double.isNaN(neighborAvg)) {
                    spread.put(adm, MetricValue.of((neighborAvg - t.villaPpm2()) / t.villaPpm2() * 100,
                            t.villaCount()));
                }
            }
        });
        values.put(Metric.APT_GAP, aptGap);
        values.put(Metric.SPREAD_ROOM, spread);
        values.put(Metric.RENT_LEVEL, rentLevel);
        values.put(Metric.RENT_YIELD, rentYield);
        values.put(Metric.POPULATION, population());
        values.put(Metric.BUS_ROUTES, busRoutes());
        values.put(Metric.SUBWAY_WALK, subwayWalk());
        values.put(Metric.MART_PRICE, martPrice());
        values.put(Metric.TRADE_ACTIVITY, tradeActivity(trades));
        values.put(Metric.NEW_SUPPLY, newSupply());
        return values;
    }

    public Map<String, TradeSummary> tradeSummaries() {
        LocalDate from = LocalDate.now().minusMonths(12);
        LocalDate prevFrom = from.minusMonths(12);
        double rate = properties.analysis().rentConversionRate();
        Map<String, TradeSummary> result = new HashMap<>();
        jdbc.query("""
                SELECT adm_cd,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area)
                    FILTER (WHERE kind = 'VILLA_SALE' AND deal_date >= ?) AS villa_ppm2,
                  count(*) FILTER (WHERE kind = 'VILLA_SALE' AND deal_date >= ?) AS villa_count,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area)
                    FILTER (WHERE kind = 'VILLA_SALE' AND deal_date < ?) AS villa_ppm2_prev,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY price / exclusive_area)
                    FILTER (WHERE kind = 'APT_SALE' AND deal_date >= ?) AS apt_ppm2,
                  count(*) FILTER (WHERE kind = 'APT_SALE' AND deal_date >= ?) AS apt_count,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY (monthly_rent + deposit * ? / 12.0) / exclusive_area)
                    FILTER (WHERE kind = 'VILLA_RENT' AND deal_date >= ? AND monthly_rent > 0) AS rent_ppm2,
                  count(*) FILTER (WHERE kind = 'VILLA_RENT' AND deal_date >= ? AND monthly_rent > 0) AS rent_count,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY price)
                    FILTER (WHERE kind = 'VILLA_SALE' AND deal_date >= ?) AS median_price
                FROM real_trade
                WHERE adm_cd IS NOT NULL AND NOT cancelled AND deal_date >= ?
                GROUP BY adm_cd
                """, rs -> {
                    result.put(rs.getString("adm_cd"), new TradeSummary(
                            (Double) rs.getObject("villa_ppm2"), rs.getInt("villa_count"),
                            (Double) rs.getObject("villa_ppm2_prev"),
                            (Double) rs.getObject("apt_ppm2"), rs.getInt("apt_count"),
                            (Double) rs.getObject("rent_ppm2"), rs.getInt("rent_count"),
                            (Double) rs.getObject("median_price")));
                }, Date.valueOf(from), Date.valueOf(from), Date.valueOf(from), Date.valueOf(from), Date.valueOf(from),
                rate, Date.valueOf(from), Date.valueOf(from), Date.valueOf(from), Date.valueOf(prevFrom));
        return result;
    }

    public Map<String, MetricValue> publicPriceRatio() {
        Map<String, MetricValue> result = new HashMap<>();
        jdbc.query("""
                SELECT t.adm_cd,
                  percentile_cont(0.5) WITHIN GROUP (ORDER BY t.price * 10000.0 / op.price) AS ratio,
                  count(*) AS n
                FROM real_trade t
                JOIN LATERAL (
                  SELECT o.price FROM official_price o
                  WHERE o.sgg_cd = t.sgg_cd AND o.umd_nm = t.umd_nm AND o.jibun = t.jibun
                    AND abs(o.exclusive_area - t.exclusive_area) < 1
                    AND o.base_year <= extract(year FROM t.deal_date)
                  ORDER BY o.base_year DESC, abs(o.exclusive_area - t.exclusive_area)
                  LIMIT 1) op ON TRUE
                WHERE t.kind = 'VILLA_SALE' AND NOT t.cancelled AND t.adm_cd IS NOT NULL AND t.deal_date >= ?
                GROUP BY t.adm_cd
                """, rs -> {
                    result.put(rs.getString("adm_cd"), MetricValue.of(rs.getDouble("ratio"), rs.getInt("n")));
                }, Date.valueOf(LocalDate.now().minusMonths(12)));
        return result;
    }

    private Map<String, MetricValue> population() {
        DateTimeFormatter ym = DateTimeFormatter.ofPattern("yyyyMM");
        String latest = jdbc.queryForObject("SELECT max(base_ym) FROM region_population", String.class);
        Map<String, MetricValue> result = new HashMap<>();
        if (latest == null) {
            return result;
        }
        String past = YearMonth.parse(latest, ym).minusMonths(12).format(ym);
        jdbc.query("""
                SELECT cur.adm_cd, cur.households, cur.single_households, cur.move_in, cur.move_out,
                       prev.households AS prev_households
                FROM region_population cur
                LEFT JOIN region_population prev ON prev.adm_cd = cur.adm_cd AND prev.base_ym = ?
                WHERE cur.base_ym = ?
                """, rs -> {
                    int households = rs.getInt("households");
                    if (households <= 0) {
                        return;
                    }
                    double change = rs.getObject("prev_households") == null ? 0
                            : (households - rs.getInt("prev_households")) * 100.0 / rs.getInt("prev_households");
                    double netInflow = (rs.getInt("move_in") - rs.getInt("move_out")) * 100.0 / households;
                    double singleRatio = rs.getInt("single_households") * 1.0 / households;
                    result.put(rs.getString("adm_cd"), MetricValue.of(change + netInflow + singleRatio * 10, null));
                }, past, latest);
        return result;
    }

    private Map<String, MetricValue> busRoutes() {
        return pointQuery("""
                SELECT r.adm_cd, coalesce(sum(p.route_count), 0) AS v
                FROM region r
                LEFT JOIN poi p ON p.category = 'BUS_STOP'
                  AND ST_DWithin(p.geom::geography, ST_SetSRID(ST_MakePoint(r.center_lng, r.center_lat), 4326)::geography, 500)
                WHERE r.center_lat IS NOT NULL AND EXISTS (SELECT 1 FROM poi WHERE category = 'BUS_STOP')
                GROUP BY r.adm_cd
                """);
    }

    private Map<String, MetricValue> subwayWalk() {
        return pointQuery("""
                SELECT r.adm_cd,
                  (SELECT ST_Distance(p.geom::geography, ST_SetSRID(ST_MakePoint(r.center_lng, r.center_lat), 4326)::geography)
                   FROM poi p WHERE p.category = 'SUBWAY'
                   ORDER BY p.geom <-> ST_SetSRID(ST_MakePoint(r.center_lng, r.center_lat), 4326) LIMIT 1) * 1.3 / 75.0 AS v
                FROM region r
                WHERE r.center_lat IS NOT NULL AND EXISTS (SELECT 1 FROM poi WHERE category = 'SUBWAY')
                """);
    }

    private Map<String, MetricValue> martPrice() {
        return pointQuery("""
                SELECT r.adm_cd,
                  (SELECT p.price_index FROM poi p
                   WHERE p.category = 'MART' AND p.price_index IS NOT NULL
                     AND ST_DWithin(p.geom::geography, ST_SetSRID(ST_MakePoint(r.center_lng, r.center_lat), 4326)::geography, 3000)
                   ORDER BY p.geom <-> ST_SetSRID(ST_MakePoint(r.center_lng, r.center_lat), 4326) LIMIT 1) AS v
                FROM region r
                WHERE r.center_lat IS NOT NULL AND EXISTS (SELECT 1 FROM poi WHERE category = 'MART')
                """);
    }

    private Map<String, MetricValue> newSupply() {
        String from = YearMonth.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        String to = YearMonth.now().plusMonths(24).format(DateTimeFormatter.ofPattern("yyyyMM"));
        Map<String, MetricValue> result = new HashMap<>();
        jdbc.query("""
                SELECT r.adm_cd, coalesce(sum(s.households), 0) AS v
                FROM region r
                LEFT JOIN supply_project s ON s.move_in_ym BETWEEN ? AND ?
                  AND ST_DWithin(s.geom::geography, ST_SetSRID(ST_MakePoint(r.center_lng, r.center_lat), 4326)::geography, 1000)
                WHERE r.center_lat IS NOT NULL AND EXISTS (SELECT 1 FROM supply_project)
                GROUP BY r.adm_cd
                """, rs -> {
                    result.put(rs.getString("adm_cd"), MetricValue.of(rs.getDouble("v"), null));
                }, from, to);
        return result;
    }

    private Map<String, MetricValue> tradeActivity(Map<String, TradeSummary> trades) {
        Map<String, MetricValue> result = new HashMap<>();
        String latest = jdbc.queryForObject("SELECT max(base_ym) FROM region_population", String.class);
        if (latest == null) {
            return result;
        }
        jdbc.query("SELECT adm_cd, households FROM region_population WHERE base_ym = ? AND households > 0", rs -> {
            String adm = rs.getString("adm_cd");
            TradeSummary t = trades.get(adm);
            int count = t == null ? 0 : t.villaCount();
            result.put(adm, MetricValue.of(count * 1000.0 / rs.getInt("households"), null));
        }, latest);
        return result;
    }

    private Map<String, MetricValue> pointQuery(String sql) {
        Map<String, MetricValue> result = new HashMap<>();
        jdbc.query(sql, rs -> {
            Object v = rs.getObject("v");
            if (v != null) {
                result.put(rs.getString("adm_cd"), MetricValue.of(((Number) v).doubleValue(), null));
            }
        });
        return result;
    }

    /** 인접 행정동 (경계가 맞닿은 동). */
    public Map<String, List<String>> neighbors() {
        Map<String, List<String>> result = new HashMap<>();
        jdbc.query("""
                SELECT a.adm_cd AS a, b.adm_cd AS b
                FROM region a JOIN region b
                  ON a.sgg_cd IS NOT NULL AND a.adm_cd <> b.adm_cd AND a.sido_cd = b.sido_cd
                 AND a.geom && b.geom AND ST_Intersects(a.geom, b.geom)
                WHERE EXISTS (SELECT 1 FROM real_trade t WHERE t.adm_cd = a.adm_cd)
                """, rs -> {
                    result.computeIfAbsent(rs.getString("a"), k -> new java.util.ArrayList<>()).add(rs.getString("b"));
                });
        return result;
    }

    /** 조합설립 이후 단계 정비구역이 동 면적에서 차지하는 비율. */
    public Map<String, Double> lateStageZoneRatio() {
        Map<String, Double> result = new HashMap<>();
        jdbc.query("""
                SELECT r.adm_cd,
                  sum(ST_Area(ST_Intersection(z.geom, r.geom)::geography)) / nullif(r.area_m2, 0) AS ratio
                FROM region r JOIN redevelopment_zone z ON z.geom && r.geom AND ST_Intersects(z.geom, r.geom)
                WHERE z.stage IN ('조합설립인가', '사업시행인가', '관리처분인가')
                GROUP BY r.adm_cd, r.area_m2
                """, rs -> {
                    result.put(rs.getString("adm_cd"), rs.getDouble("ratio"));
                });
        return result;
    }

    public Map<String, Integer> zoneCounts() {
        Map<String, Integer> result = new HashMap<>();
        jdbc.query("""
                SELECT r.adm_cd, count(z.id) AS n
                FROM region r JOIN redevelopment_zone z ON z.geom && r.geom AND ST_Intersects(z.geom, r.geom)
                GROUP BY r.adm_cd
                """, rs -> {
                    result.put(rs.getString("adm_cd"), rs.getInt("n"));
                });
        return result;
    }

    public Map<String, Integer> listingCounts() {
        Map<String, Integer> result = new HashMap<>();
        jdbc.query("SELECT adm_cd, count(*) AS n FROM listing WHERE status = 'ACTIVE' AND adm_cd IS NOT NULL GROUP BY adm_cd",
                rs -> {
                    result.put(rs.getString("adm_cd"), rs.getInt("n"));
                });
        return result;
    }
}
