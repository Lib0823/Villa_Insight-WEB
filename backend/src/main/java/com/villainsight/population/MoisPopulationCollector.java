package com.villainsight.population;

import com.villainsight.common.config.AppProperties;
import com.villainsight.ingest.IngestResult;
import com.villainsight.trade.infra.PublicDataApiException;
import com.villainsight.trade.infra.PublicDataHttp;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 행정동 인구·세대·1인 세대(행정안전부 주민등록 통계, 공공데이터포털).
 * 인구·세대: admmPpltnHhStus, 세대원수별 세대: admmHsmbHh. 최근 달과 12개월 전 달을 받아 세대 증감을 본다.
 * 통계는 다음 달 초에 올라오므로 지난달부터 거슬러 찾는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MoisPopulationCollector {

    static final String PPLTN = "/1741000/admmPpltnHhStus/selectAdmmPpltnHhStus";
    static final String HSMB = "/1741000/admmHsmbHh/selectAdmmHsmbHh";
    static final String STDG = "/1741000/stdgPpltnHhStus/selectStdgPpltnHhStus";
    private static final DateTimeFormatter YM = DateTimeFormatter.ofPattern("yyyyMM");
    private static final int PAGE_SIZE = 100;

    private final PublicDataHttp http;
    private final JsonMapper mapper;
    private final AppProperties properties;
    private final JdbcTemplate jdbc;

    public boolean available() {
        return !properties.isSampleMode() && properties.publicData().hasKey();
    }

    public boolean hasData() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM region_population", Integer.class);
        return n != null && n > 0;
    }

    public IngestResult collect() {
        int saved = 0;
        int fetched = 0;
        for (String sido : properties.sample().sidoCodeList()) {
            String admm = sido + "00000000";
            YearMonth latest = latestMonth(admm);
            // 시도 코드로는 읍면동(lv=3)이 안 나와서, 시군구 목록(lv=2)을 받은 뒤 시군구마다 읍면동을 받는다.
            List<String> sggs = items(PPLTN, admm, latest, 1, PAGE_SIZE, "2").stream()
                    .map(it -> it.path("admmCd").asString("")).filter(cd -> !cd.isBlank()).toList();
            for (YearMonth ym : List.of(latest, latest.minusMonths(12))) {
                for (String sgg : sggs) {
                    Map<String, Row> rows = fetchMonth(sgg, ym);
                    fetched += rows.size();
                    saved += save(ym, rows);
                }
            }
        }
        log.info("행정동 인구·세대 적재: 받은 {}건, 반영 {}건", fetched, saved);
        return IngestResult.of(fetched, saved);
    }

    /** 시도의 법정동 코드(10자리) 목록. 법정동별 인구 통계(stdgPpltnHhStus)에서 시군구마다 읍면동을 받는다. */
    public List<String> legalDongCodes(String sido) {
        String admm = sido + "00000000";
        YearMonth ym = latestMonth(admm);
        List<String> codes = new ArrayList<>();
        for (JsonNode sgg : items(PPLTN, admm, ym, 1, PAGE_SIZE, "2")) {
            String sggCd = sgg.path("admmCd").asString("");
            if (sggCd.length() < 5) {
                continue;
            }
            for (int page = 1; page <= 10; page++) {
                List<JsonNode> rows = stdgItems(sggCd.substring(0, 5) + "00000", ym, page);
                rows.stream().map(r -> r.path("stdgCd").asString("")).filter(cd -> cd.length() == 10).forEach(codes::add);
                if (rows.size() < PAGE_SIZE) {
                    break;
                }
            }
        }
        return codes.stream().distinct().toList();
    }

    private List<JsonNode> stdgItems(String stdgCd, YearMonth ym, int page) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("stdgCd", stdgCd);
        params.put("srchFrYm", ym.format(YM));
        params.put("srchToYm", ym.format(YM));
        params.put("lv", "3");
        params.put("type", "JSON");
        params.put("numOfRows", String.valueOf(PAGE_SIZE));
        params.put("pageNo", String.valueOf(page));
        return parseItems(mapper, http.get(STDG, params));
    }

    private YearMonth latestMonth(String admm) {
        YearMonth ym = YearMonth.now().minusMonths(1);
        for (int i = 0; i < 4; i++, ym = ym.minusMonths(1)) {
            if (!items(PPLTN, admm, ym, 1, 1, "2").isEmpty()) {
                return ym;
            }
        }
        throw new PublicDataApiException("행정동 인구 통계를 최근 넉 달 안에서 찾지 못했습니다");
    }

    record Row(Integer population, Integer households, Integer totalHouseholds, Integer single) {
    }

    Map<String, Row> fetchMonth(String admm, YearMonth ym) {
        Map<String, Integer[]> pop = new HashMap<>();
        for (JsonNode it : all(PPLTN, admm, ym)) {
            pop.put(it.path("admmCd").asString(""), new Integer[] {num(it, "totNmprCnt"), num(it, "hhCnt")});
        }
        Map<String, Row> rows = new LinkedHashMap<>();
        Map<String, Integer[]> hsmb = new HashMap<>();
        for (JsonNode it : all(HSMB, admm, ym)) {
            hsmb.put(it.path("admmCd").asString(""), new Integer[] {num(it, "totHhCnt"), num(it, "hhNmprCnt1")});
        }
        pop.forEach((cd, p) -> {
            Integer[] h = hsmb.getOrDefault(cd, new Integer[] {null, null});
            rows.put(cd, new Row(p[0], p[1], h[0], h[1]));
        });
        return rows;
    }

    private List<JsonNode> all(String path, String admm, YearMonth ym) {
        List<JsonNode> out = new ArrayList<>();
        for (int page = 1; page <= 20; page++) {
            List<JsonNode> items = items(path, admm, ym, page, PAGE_SIZE, "3");
            out.addAll(items);
            if (items.size() < PAGE_SIZE) {
                break;
            }
        }
        return out;
    }

    private List<JsonNode> items(String path, String admm, YearMonth ym, int page, int size, String lv) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("admmCd", admm);
        params.put("srchFrYm", ym.format(YM));
        params.put("srchToYm", ym.format(YM));
        params.put("lv", lv);
        params.put("type", "JSON");
        params.put("numOfRows", String.valueOf(size));
        params.put("pageNo", String.valueOf(page));
        return parseItems(mapper, http.get(path, params));
    }

    /** 응답 껍데기 이름이 문서마다 달라 'item' 을 찾아 내려간다. 오류 응답은 예외. */
    static List<JsonNode> parseItems(JsonMapper mapper, String json) {
        JsonNode root = mapper.readTree(json);
        JsonNode err = root.path("OpenAPI_ServiceResponse").path("cmmMsgHeader");
        if (!err.isMissingNode()) {
            throw new PublicDataApiException("행정안전부 API 오류: " + err.path("errMsg").asString(""));
        }
        JsonNode item = root.findValue("item");
        List<JsonNode> out = new ArrayList<>();
        if (item == null) {
            return out;
        }
        if (item.isArray()) {
            item.forEach(out::add);
        } else if (item.isObject()) {
            out.add(item);
        }
        return out;
    }

    private int save(YearMonth ym, Map<String, Row> rows) {
        List<Object[]> args = new ArrayList<>();
        rows.forEach((cd, r) -> args.add(new Object[] {cd, ym.format(YM), r.population(),
            r.households() != null ? r.households() : r.totalHouseholds(), r.single(), cd}));
        int[] done = jdbc.batchUpdate("""
                INSERT INTO region_population (adm_cd, base_ym, population, households, single_households)
                SELECT ?, ?, ?, ?, ? WHERE EXISTS (SELECT 1 FROM region WHERE adm_cd = ?)
                ON CONFLICT (adm_cd, base_ym) DO UPDATE SET population = EXCLUDED.population,
                  households = EXCLUDED.households, single_households = EXCLUDED.single_households
                """, args);
        int n = 0;
        for (int d : done) {
            n += Math.max(d, 0);
        }
        return n;
    }

    private static Integer num(JsonNode it, String field) {
        String v = it.path(field).asString("").replace(",", "").trim();
        try {
            return v.isEmpty() ? null : (int) Math.round(Double.parseDouble(v));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
