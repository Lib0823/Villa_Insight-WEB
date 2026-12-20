package com.villainsight.listing.source;

import com.villainsight.listing.domain.ListingSource;
import com.villainsight.trade.infra.PublicDataHttp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * LH 분양·임대 공고 (한국토지주택공사_분양임대공고문 조회, 공공데이터포털). 응답은 JSON 배열.
 *
 * <p>공고 대부분은 전국의 임대주택·상가 모집이라 서울 빌라를 사려는 사람과 상관없다. 서울(또는 전국) 대상의
 * 분양주택 공고 중 아직 접수 중인 것만 매물로 남긴다. 지금은 0건인 날이 많다.
 */
@RequiredArgsConstructor
public class LhNoticeAdapter implements ListingSourceAdapter {

    private static final String PATH = "/B552555/lhLeaseNoticeInfo1/lhLeaseNoticeInfo1";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");
    /** 05 분양주택만. 01 토지(상업·자족용지), 06 임대주택·13 주거복지(매입임대)·22 상가는 살 수 있는 집이 아니다. */
    static final Set<String> SALE_TYPES = Set.of("05");
    private static final Set<String> REGIONS = Set.of("서울특별시", "전국");

    private final PublicDataHttp http;
    private final JsonMapper mapper;

    @Override
    public ListingSource source() {
        return ListingSource.LH;
    }

    @Override
    public boolean snapshot() {
        return true;
    }

    @Override
    public boolean emptyIsNormal() {
        return true;
    }

    @Override
    public List<ListingDraft> fetch() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("PG_SZ", "1000");
        params.put("PAGE", "1");
        params.put("PAN_NT_ST_DT", LocalDate.now().minusDays(60).format(DATE));
        params.put("PAN_ED_DT", LocalDate.now().plusDays(60).format(DATE));
        return parse(mapper.readTree(http.get(PATH, params)));
    }

    static List<ListingDraft> parse(JsonNode root) {
        List<ListingDraft> drafts = new ArrayList<>();
        for (JsonNode block : root) {
            for (JsonNode item : block.path("dsList")) {
                String id = item.path("PAN_ID").asString("");
                String region = item.path("CNP_CD_NM").asString("");
                if (id.isBlank() || !REGIONS.contains(region)
                        || !SALE_TYPES.contains(item.path("UPP_AIS_TP_CD").asString(""))
                        || "접수마감".equals(item.path("PAN_SS").asString(""))) {
                    continue;
                }
                drafts.add(ListingDraft.builder()
                        .externalId(id)
                        .title("[LH " + item.path("AIS_TP_CD_NM").asString("공고") + "] "
                                + item.path("PAN_NM").asString())
                        .address(region)
                        .url(item.path("DTL_URL").asString())
                        .closesAt(closeOf(item.path("CLSG_DT").asString("")))
                        .build());
            }
        }
        return drafts;
    }

    static java.time.OffsetDateTime closeOf(String v) {
        try {
            return v.isBlank() ? null
                    : LocalDate.parse(v, DATE).atTime(18, 0).atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
