package com.villainsight.building;

import com.villainsight.common.config.AppProperties;
import com.villainsight.geo.KakaoGeocoder;
import com.villainsight.trade.infra.PublicDataHttp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 건축물대장 표제부(공공데이터포털 "국토교통부_건축HUB_건축물대장정보 서비스", getBrTitleInfo).
 * 매물을 분석할 때 필요한 지번만 그때그때 받아 building 테이블에 쌓는다.
 * 활용신청이 안 된 키(SERVICE_KEY_IS_NOT_REGISTERED)면 한 번 알리고 조용히 건너뛴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BuildingRegisterClient {

    static final String PATH = "/1613000/BldRgstHubService/getBrTitleInfo";
    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;

    private final PublicDataHttp http;
    private final JsonMapper mapper;
    private final KakaoGeocoder geocoder;
    private final AppProperties properties;
    private final JdbcTemplate jdbc;
    private final org.springframework.transaction.PlatformTransactionManager txManager;
    private final AtomicBoolean notRegistered = new AtomicBoolean(false);

    public boolean available() {
        return !properties.isSampleMode() && properties.publicData().hasKey() && geocoder.available()
                && !notRegistered.get();
    }

    /** 표제부 한 동(주건축물) 요약. */
    public record Title(String name, String mainUse, LocalDate approvalDate, int groundFloors, int undergroundFloors,
                        int households, int parkingSpaces, int elevators, double siteArea) {
    }

    /**
     * 주소로 법정동 코드를 찾고 표제부를 받아 building 에 저장한다. 찾으면 true.
     * 한 지번에 동이 여러 개면 세대수·승강기는 합, 대지면적·주차는 최댓값(대지 단위), 층수는 가장 높은 동 기준.
     */
    public boolean fetchAndStore(String address, String sggCd, String umdNm, String jibun) {
        if (!available() || jibun == null || umdNm == null) {
            return false;
        }
        var parcel = geocoder.resolve(address);
        if (parcel.isEmpty()) {
            return false;
        }
        String bCode = parcel.get().bCode();
        String[] parts = jibun.split("-");
        Map<String, String> params = new LinkedHashMap<>();
        params.put("sigunguCd", bCode.substring(0, 5));
        params.put("bjdongCd", bCode.substring(5, 10));
        params.put("platGbCd", "0");
        params.put("bun", String.format("%04d", Integer.parseInt(parts[0])));
        params.put("ji", String.format("%04d", parts.length > 1 ? Integer.parseInt(parts[1]) : 0));
        params.put("_type", "json");
        params.put("numOfRows", "50");
        params.put("pageNo", "1");
        String body;
        try {
            body = http.get(PATH, params);
        } catch (RuntimeException e) {
            log.debug("건축물대장 조회 실패 {}: {}", address, e.getMessage());
            return false;
        }
        if (body.contains("SERVICE_KEY_IS_NOT_REGISTERED")) {
            if (notRegistered.compareAndSet(false, true)) {
                log.warn("건축물대장 API 활용신청이 안 된 키입니다. 공공데이터포털에서 '국토교통부_건축HUB_건축물대장정보 서비스'를 신청하세요.");
            }
            return false;
        }
        Optional<Title> title = summarize(parse(body));
        // 분석은 읽기 전용 트랜잭션 안에서 불리므로 저장은 새 트랜잭션으로 한다.
        var tx = new org.springframework.transaction.support.TransactionTemplate(txManager);
        tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        title.ifPresent(t -> tx.executeWithoutResult(status -> jdbc.update("""
                INSERT INTO building (sgg_cd, umd_nm, jibun, adm_cd, name, main_use, approval_date, ground_floors,
                  underground_floors, households, parking_spaces, elevators, site_area, lat, lng, slope_percent, flood_history)
                VALUES (?, ?, ?, (SELECT adm_cd FROM region WHERE ST_Contains(geom, ST_SetSRID(ST_MakePoint(?, ?), 4326)) LIMIT 1),
                  ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, false)
                ON CONFLICT DO NOTHING
                """, sggCd, umdNm, jibun, parcel.get().lng(), parcel.get().lat(), t.name(), t.mainUse(),
                t.approvalDate() == null ? null : java.sql.Date.valueOf(t.approvalDate()), t.groundFloors(),
                t.undergroundFloors(), t.households(), t.parkingSpaces(), t.elevators(), t.siteArea(),
                parcel.get().lat(), parcel.get().lng())));
        return title.isPresent();
    }

    List<JsonNode> parse(String body) {
        JsonNode item = mapper.readTree(body).path("response").path("body").path("items").path("item");
        List<JsonNode> out = new ArrayList<>();
        if (item.isArray()) {
            item.forEach(out::add);
        } else if (item.isObject()) {
            out.add(item);
        }
        return out;
    }

    static Optional<Title> summarize(List<JsonNode> items) {
        if (items.isEmpty()) {
            return Optional.empty();
        }
        JsonNode main = items.stream()
                .filter(i -> "주건축물".equals(i.path("mainAtchGbCdNm").asString("")))
                .max((a, b) -> Integer.compare(a.path("grndFlrCnt").asInt(0), b.path("grndFlrCnt").asInt(0)))
                .orElse(items.getFirst());
        int households = items.stream().mapToInt(i -> i.path("hhldCnt").asInt(0) + i.path("fmlyCnt").asInt(0)).sum();
        // 주차 대수는 대지 단위 값이 동마다 반복돼 들어온다.
        int parking = items.stream().mapToInt(i -> i.path("indrMechUtcnt").asInt(0) + i.path("oudrMechUtcnt").asInt(0)
                + i.path("indrAutoUtcnt").asInt(0) + i.path("oudrAutoUtcnt").asInt(0)).max().orElse(0);
        int elevators = items.stream().mapToInt(i -> i.path("rideUseElvtCnt").asInt(0)).sum();
        double site = items.stream().mapToDouble(i -> parseDouble(i.path("platArea").asString(""))).max().orElse(0);
        String day = main.path("useAprDay").asString("").trim();
        LocalDate approval = null;
        if (day.length() == 8 && day.chars().allMatch(Character::isDigit) && !day.startsWith("0")) {
            try {
                approval = LocalDate.parse(day, YMD);
            } catch (RuntimeException ignored) {
                approval = null;
            }
        }
        String name = main.path("bldNm").asString("").trim();
        return Optional.of(new Title(name.isEmpty() ? null : name, main.path("mainPurpsCdNm").asString("").trim(),
                approval, main.path("grndFlrCnt").asInt(0), main.path("ugrndFlrCnt").asInt(0), households, parking,
                elevators, site));
    }

    private static double parseDouble(String s) {
        try {
            return s.isBlank() ? 0 : Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
