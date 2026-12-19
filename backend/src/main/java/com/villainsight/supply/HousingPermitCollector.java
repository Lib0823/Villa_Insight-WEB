package com.villainsight.supply;

import com.villainsight.common.config.AppProperties;
import com.villainsight.geo.KakaoGeocoder;
import com.villainsight.ingest.IngestResult;
import com.villainsight.population.MoisPopulationCollector;
import com.villainsight.trade.infra.PublicDataHttp;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 신규 공급(건축HUB 주택인허가 기본개요, 공공데이터포털). 법정동마다 주택건설 사업계획 승인 건을 받아
 * 아직 사용승인 전이고 사용승인 예정일이 있는 공동주택만 '입주 예정'으로 남긴다. 위치는 대지 지번을 카카오로 바꾼다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HousingPermitCollector {

    static final String PATH = "/1613000/HsPmsHubService/getHpBasisOulnInfo";
    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter YM = DateTimeFormatter.ofPattern("yyyyMM");
    private static final int PAGE_SIZE = 100;
    /** 사업계획 승인 후 입주까지 길게는 몇 년 걸려서 승인일을 넉넉히 본다. */
    private static final int APPROVAL_YEARS_BACK = 8;

    private final PublicDataHttp http;
    private final JsonMapper mapper;
    private final MoisPopulationCollector population;
    private final KakaoGeocoder geocoder;
    private final AppProperties properties;
    private final JdbcTemplate jdbc;

    public boolean available() {
        return !properties.isSampleMode() && properties.publicData().hasKey() && geocoder.available();
    }

    public boolean hasData() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM supply_project", Integer.class);
        return n != null && n > 0;
    }

    record Project(String name, int households, String moveInYm, String address) {
    }

    @Transactional
    public IngestResult collect() {
        List<Project> projects = new ArrayList<>();
        int fetched = 0;
        for (String sido : properties.sample().sidoCodeList()) {
            for (String stdgCd : population.legalDongCodes(sido)) {
                for (JsonNode it : fetchDong(stdgCd)) {
                    fetched++;
                    toProject(it).ifPresent(projects::add);
                }
            }
        }
        List<Object[]> rows = new ArrayList<>();
        for (Project p : projects) {
            geocoder.locate(p.address()).ifPresent(pt ->
                    rows.add(new Object[] {p.name(), p.households(), p.moveInYm(), pt.lat(), pt.lng()}));
        }
        jdbc.update("DELETE FROM supply_project");
        jdbc.batchUpdate("INSERT INTO supply_project (name, households, move_in_ym, lat, lng) VALUES (?, ?, ?, ?, ?)", rows);
        log.info("신규 공급: 인허가 {}건 중 입주 예정 {}건, 위치 찾음 {}건", fetched, projects.size(), rows.size());
        return IngestResult.of(fetched, rows.size());
    }

    private List<JsonNode> fetchDong(String stdgCd) {
        List<JsonNode> out = new ArrayList<>();
        for (int page = 1; page <= 30; page++) {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("sigunguCd", stdgCd.substring(0, 5));
            params.put("bjdongCd", stdgCd.substring(5, 10));
            params.put("startDate", LocalDate.now().minusYears(APPROVAL_YEARS_BACK).format(YMD));
            params.put("endDate", LocalDate.now().format(YMD));
            params.put("_type", "json");
            params.put("numOfRows", String.valueOf(PAGE_SIZE));
            params.put("pageNo", String.valueOf(page));
            JsonNode body = mapper.readTree(http.get(PATH, params)).path("response").path("body");
            JsonNode item = body.path("items").path("item");
            if (item.isArray()) {
                item.forEach(out::add);
            } else if (item.isObject()) {
                out.add(item);
            }
            if (page * PAGE_SIZE >= body.path("totalCount").asInt(0)) {
                break;
            }
        }
        return out;
    }

    /** 공동주택이고, 사용승인 전이며, 사용승인 예정일이 지난 6개월 이후인 건만. */
    static Optional<Project> toProject(JsonNode it) {
        int households = it.path("totHhldCnt").asInt(0);
        String done = it.path("useInsptDay").asString("").trim();
        String sched = it.path("useInsptSchedDay").asString("").trim();
        if (households <= 0 || !done.isEmpty() || sched.length() < 6 || !sched.chars().allMatch(Character::isDigit)) {
            return Optional.empty();
        }
        if (!it.path("purpsCdNm").asString("").contains("공동주택")) {
            return Optional.empty();
        }
        String moveIn = sched.substring(0, 6);
        if (moveIn.compareTo(YearMonth.now().minusMonths(6).format(YM)) < 0) {
            return Optional.empty();
        }
        String name = it.path("bldNm").asString("").trim();
        String address = it.path("platPlc").asString("").replace("번지", "").trim();
        return Optional.of(new Project(name.isEmpty() ? address : name, households, moveIn, address));
    }
}
