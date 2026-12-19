package com.villainsight.poi;

import com.villainsight.common.config.AppProperties;
import com.villainsight.geo.KakaoGeocoder;
import com.villainsight.ingest.IngestResult;
import com.villainsight.zone.infra.SeoulOpenApiClient;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

/**
 * 시장·마트 물가(서울 열린데이터광장 생필품 농수축산물 가격, ListNecessariesPricesService).
 * 가장 최근 달 자료로 품목마다 서울 중앙값 대비 비율을 구해 평균 낸 값을 가격지수(100 = 서울 중앙값)로 쓴다.
 * 위치는 "구 이름 + 시장 이름"을 카카오 장소 검색으로 찾는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MartPriceCollector {

    static final String SERVICE = "ListNecessariesPricesService";
    /** 최신순으로 오므로 앞에서 이만큼만 보면 최근 달이 다 들어온다. */
    private static final int SCAN_ROWS = 30_000;
    private static final int MIN_ITEMS = 10;

    private final SeoulOpenApiClient client;
    private final KakaoGeocoder geocoder;
    private final AppProperties properties;
    private final JdbcTemplate jdbc;

    public boolean available() {
        return !properties.isSampleMode() && client.available() && geocoder.available();
    }

    public boolean hasData() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM poi WHERE category = 'MART'", Integer.class);
        return n != null && n > 0;
    }

    record Market(String name, String sggName) {
    }

    @Transactional
    public IngestResult collect() {
        List<JsonNode> rows = client.rows(SERVICE, SCAN_ROWS);
        Map<Market, Double> index = priceIndex(rows);
        List<Object[]> out = new ArrayList<>();
        index.forEach((m, v) -> geocoder.place(m.sggName() + " " + m.name())
                .ifPresent(p -> out.add(new Object[] {m.name(), p.lat(), p.lng(), v})));
        jdbc.update("DELETE FROM poi WHERE category = 'MART'");
        jdbc.batchUpdate("INSERT INTO poi (category, name, lat, lng, price_index) VALUES ('MART', ?, ?, ?, ?)", out);
        log.info("시장·마트 물가: {}곳 지수 계산, 위치 찾음 {}곳", index.size(), out.size());
        return IngestResult.of(index.size(), out.size());
    }

    static Map<Market, Double> priceIndex(List<JsonNode> rows) {
        String latest = rows.stream().map(r -> r.path("YM").asString("")).filter(s -> !s.isBlank())
                .max(String::compareTo).orElse("");
        Map<String, Map<Market, Double>> byItem = new HashMap<>();
        for (JsonNode r : rows) {
            if (!latest.equals(r.path("YM").asString(""))) {
                continue;
            }
            double price;
            try {
                price = Double.parseDouble(r.path("PRC").asString("").replace(",", ""));
            } catch (NumberFormatException e) {
                continue;
            }
            if (price <= 0) {
                continue;
            }
            Market m = new Market(r.path("MRKT_MART_NM").asString("").trim(), r.path("SGG_NM").asString("").trim());
            byItem.computeIfAbsent(r.path("ITEM_CD").asString(""), k -> new HashMap<>()).put(m, price);
        }
        Map<Market, double[]> sums = new HashMap<>();
        byItem.values().forEach(prices -> {
            if (prices.size() < 3) {
                return;
            }
            double median = median(new ArrayList<>(prices.values()));
            prices.forEach((m, p) -> {
                double[] acc = sums.computeIfAbsent(m, k -> new double[2]);
                acc[0] += p / median;
                acc[1]++;
            });
        });
        Map<Market, Double> index = new HashMap<>();
        sums.forEach((m, acc) -> {
            if (acc[1] >= MIN_ITEMS && !m.name().isBlank()) {
                index.put(m, Math.round(acc[0] / acc[1] * 1000) / 10.0);
            }
        });
        return index;
    }

    private static double median(List<Double> values) {
        values.sort(Double::compare);
        int n = values.size();
        return n % 2 == 1 ? values.get(n / 2) : (values.get(n / 2 - 1) + values.get(n / 2)) / 2;
    }
}
