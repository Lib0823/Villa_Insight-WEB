package com.villainsight.zone.source;

import com.villainsight.common.config.AppProperties;
import com.villainsight.zone.infra.SeoulOpenApiClient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 서울시 도시계획 정비사업 현황 (열린데이터광장 OA-20281, 서비스 upisRebuild, 일간 갱신, 이용 제한 없음).
 * 한 구역의 결정 이력(신규·변경·해제)이 행마다 오므로 구역 이름별 최신 결정만 남긴다.
 * 경계 좌표가 없어 대표 지번(PSTN_NM)과 면적(AREA_CHG_AFTR)만 넘기고, 적재할 때 근사 원으로 그린다.
 */
@Component
@RequiredArgsConstructor
public class SeoulUpisRebuildAdapter implements ZoneSourceAdapter {

    static final String SERVICE = "upisRebuild";

    private final SeoulOpenApiClient client;
    private final AppProperties properties;

    @Override
    public String source() {
        return "SEOUL_UPIS";
    }

    @Override
    public boolean available() {
        return client.available();
    }

    @Override
    public List<ZoneDraft> fetch() {
        return toDrafts(client.rows(SERVICE, 0), properties.seoul().rebuildSinceYear());
    }

    /** 이름별 최신 결정만, 해제·폐지된 구역과 sinceYear 이전에 마지막으로 결정된(이미 끝났을) 구역은 뺀다. */
    static List<ZoneDraft> toDrafts(List<JsonNode> rows, int sinceYear) {
        Map<String, JsonNode> latest = new LinkedHashMap<>();
        for (JsonNode r : rows) {
            if (zoneType(r).isEmpty()) {
                continue;
            }
            String key = text(r, "RGN_NM").replaceAll("\\s+", "");
            if (key.isEmpty()) {
                continue;
            }
            JsonNode prev = latest.get(key);
            if (prev == null || text(prev, "RPT_MNG_CD").compareTo(text(r, "RPT_MNG_CD")) < 0) {
                latest.put(key, r);
            }
        }
        List<ZoneDraft> drafts = new ArrayList<>();
        for (JsonNode r : latest.values()) {
            String type = text(r, "RPT_TYPE");
            if (type.contains("해제") || type.contains("폐지") || decidedYear(r) < sinceYear) {
                continue;
            }
            drafts.add(new ZoneDraft(text(r, "RGN_NM").replaceAll("\\s+", ""), text(r, "PRJC_CD"), text(r, "RGN_NM").trim(), zoneType(r).orElseThrow(),
                    "정비구역지정", text(r, "PSTN_NM").trim(), area(r), null));
        }
        return drafts;
    }

    /** 소분류(SCLSF)와 구역 이름으로 지도 레이어용 유형을 정한다. 정비와 무관한 의제처리구역(도시개발 등)은 빈 값. */
    static Optional<String> zoneType(JsonNode r) {
        String s = (text(r, "MCLSF") + text(r, "SCLSF") + text(r, "RGN_NM")).replaceAll("\\s+", "");
        if (s.contains("관리지역") || s.contains("모아타운") || s.contains("가로주택") || s.contains("소규모")) {
            return Optional.of("모아타운");
        }
        if (s.contains("재건축")) {
            return Optional.of("재건축");
        }
        if (s.contains("재개발") || s.contains("도시환경") || s.contains("주거환경") || s.contains("재정비촉진")
                || s.contains("정비구역")) {
            return Optional.of("재개발");
        }
        return Optional.empty();
    }

    /** RPT_MNG_CD 는 "11000AGZ" + 결정일(yyyyMMdd) + 일련번호. */
    static int decidedYear(JsonNode r) {
        String code = text(r, "RPT_MNG_CD");
        try {
            return code.length() >= 12 ? Integer.parseInt(code.substring(8, 12)) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Double area(JsonNode r) {
        for (String f : new String[] {"AREA_CHG_AFTR", "AREA_EXS"}) {
            try {
                double v = Double.parseDouble(text(r, f).replace(",", ""));
                if (v > 0) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
                // 빈 값이면 다음 필드
            }
        }
        return null;
    }

    private static String text(JsonNode r, String field) {
        return r.path(field).asString("");
    }
}
