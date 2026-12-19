package com.villainsight.poi;

import com.villainsight.common.config.AppProperties;
import com.villainsight.ingest.IngestResult;
import com.villainsight.zone.infra.SeoulOpenApiClient;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

/**
 * 지하철역·버스 정류장(서울 열린데이터광장). 버스 점수용 '정류장별 경유 노선 수'는 정류장 마스터에 없어서
 * 노선별 정류장 승하차 통계(하루치)에서 정류장마다 노선을 센다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeoulTransitCollector {

    static final String SUBWAY = "subwayStationMaster";
    static final String BUS_STOPS = "busStopLocationXyInfo";
    static final String BUS_RIDERSHIP = "CardBusStatisticsServiceNew";
    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;

    private final SeoulOpenApiClient client;
    private final AppProperties properties;
    private final JdbcTemplate jdbc;

    public boolean available() {
        return !properties.isSampleMode() && client.available();
    }

    public boolean hasData() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM poi WHERE category IN ('SUBWAY', 'BUS_STOP')", Integer.class);
        return n != null && n > 0;
    }

    @Transactional
    public IngestResult collect() {
        List<Object[]> rows = new ArrayList<>();
        for (JsonNode r : client.rows(SUBWAY, 0)) {
            Double lat = number(r, "LAT");
            Double lng = number(r, "LOT");
            if (lat != null && lng != null) {
                rows.add(new Object[] {"SUBWAY", r.path("BLDN_NM").asString(""), lat, lng, null, r.path("ROUTE").asString(null)});
            }
        }
        int subway = rows.size();
        Map<String, Integer> routes = routesPerStop();
        for (JsonNode r : client.rows(BUS_STOPS, 0)) {
            if (r.path("STOPS_TYPE").asString("").contains("선착장")) {
                continue;
            }
            Double lat = number(r, "YCRD");
            Double lng = number(r, "XCRD");
            if (lat != null && lng != null) {
                rows.add(new Object[] {"BUS_STOP", r.path("STOPS_NM").asString(""), lat, lng,
                    routes.getOrDefault(r.path("STOPS_NO").asString(""), 0), null});
            }
        }
        jdbc.update("DELETE FROM poi WHERE category IN ('SUBWAY', 'BUS_STOP')");
        jdbc.batchUpdate("INSERT INTO poi (category, name, lat, lng, route_count, line_name) VALUES (?, ?, ?, ?, ?, ?)", rows);
        log.info("교통 POI 적재: 지하철역 {}곳, 버스 정류장 {}곳(노선 집계 {}곳)", subway, rows.size() - subway, routes.size());
        return IngestResult.of(rows.size(), rows.size());
    }

    /** 최근 며칠 중 자료가 올라온 하루치로 정류장 ID 마다 경유 노선 수. 통계는 사흘쯤 늦게 올라온다. */
    Map<String, Integer> routesPerStop() {
        for (int back = 4; back <= 10; back++) {
            String day = LocalDate.now().minusDays(back).format(YMD);
            List<JsonNode> rows = client.rows(BUS_RIDERSHIP, 0, day + "/");
            if (!rows.isEmpty()) {
                return countRoutes(rows);
            }
        }
        log.warn("버스 노선별 정류장 통계를 찾지 못해 정류장 노선 수를 0으로 둡니다.");
        return Map.of();
    }

    static Map<String, Integer> countRoutes(List<JsonNode> rows) {
        Map<String, Set<String>> byStop = new HashMap<>();
        for (JsonNode r : rows) {
            String stop = r.path("STOPS_ID").asString("");
            if (!stop.isBlank()) {
                byStop.computeIfAbsent(stop, k -> new HashSet<>()).add(r.path("RTE_ID").asString(""));
            }
        }
        Map<String, Integer> counts = new HashMap<>();
        byStop.forEach((k, v) -> counts.put(k, v.size()));
        return counts;
    }

    private static Double number(JsonNode r, String field) {
        try {
            String v = r.path(field).asString("").trim();
            return v.isEmpty() ? null : Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
