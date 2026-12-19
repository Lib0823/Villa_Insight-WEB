package com.villainsight.listing.source;

import com.villainsight.listing.domain.ListingSource;
import com.villainsight.trade.infra.PublicDataApiException;
import com.villainsight.trade.infra.PublicDataHttp;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 온비드 공매 물건. 공공데이터포털 "한국자산관리공사_온비드 부동산 물건목록 조회서비스"(15157207,
 * {@code apis.data.go.kr/B010003/OnbidRlstListSrvc2/getRlstCltrList2}). 예전 캠코공매물건 조회서비스는 2026년에
 * 차세대 온비드 API 로 바뀌었다.
 *
 * <p>입찰 중·예정인 부동산 매각 물건 중 다세대·연립(빌라)만 남긴다. 수의계약 가능 여부(pvctTrgtYn)가 필수라
 * N(일반 입찰)과 Y(수의계약 가능)를 둘 다 받는다.
 */
@Slf4j
@RequiredArgsConstructor
public class OnbidListingAdapter implements ListingSourceAdapter {

    static final String PATH = "/B010003/OnbidRlstListSrvc2/getRlstCltrList2";
    /** 불용품(0004)을 뺀 재산유형 전부: 압류, 국유, 기타일반, 공유, 금융권담보, 유입, 수탁, 공공개발, 파산. */
    static final String PROPERTY_TYPES = "0007,0010,0005,0002,0003,0006,0008,0011,0013";
    private static final String SALE = "0001";
    private static final String CANCELLED = "0012";
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10;
    private static final DateTimeFormatter BID_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final String DETAIL_URL = "https://www.onbid.co.kr";

    private final PublicDataHttp http;
    private final JsonMapper mapper;
    private final List<String> sidoNames;

    @Override
    public ListingSource source() {
        return ListingSource.ONBID;
    }

    @Override
    public List<ListingDraft> fetch() {
        Map<String, ListingDraft> drafts = new LinkedHashMap<>();
        for (String sido : sidoNames) {
            for (String privateContract : List.of("N", "Y")) {
                for (int page = 1; page <= MAX_PAGES; page++) {
                    Page result = page(sido, privateContract, page);
                    result.items().stream().map(OnbidListingAdapter::toDraft)
                            .filter(d -> d != null)
                            .forEach(d -> drafts.putIfAbsent(d.externalId(), d));
                    if (page * PAGE_SIZE >= result.totalCount()) {
                        break;
                    }
                }
            }
        }
        return List.copyOf(drafts.values());
    }

    private Page page(String sido, String privateContract, int page) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("pageNo", String.valueOf(page));
        params.put("numOfRows", String.valueOf(PAGE_SIZE));
        params.put("resultType", "json");
        params.put("prptDivCd", PROPERTY_TYPES);
        params.put("pvctTrgtYn", privateContract);
        params.put("dspsMthodCd", SALE);
        params.put("lctnSdnm", sido);
        return parse(mapper, http.get(PATH, params));
    }

    record Page(List<JsonNode> items, int totalCount) {
    }

    /** 응답은 {response:{header, body}} 또는 {header, body}. item 은 한 건이면 객체, 여러 건이면 배열이다. */
    static Page parse(JsonMapper mapper, String json) {
        JsonNode root = mapper.readTree(json);
        JsonNode res = root.has("response") ? root.path("response") : root;
        String code = res.path("header").path("resultCode").asString("");
        if (!code.isEmpty() && !"00".equals(code) && !"000".equals(code)) {
            throw new PublicDataApiException("온비드 API 오류 " + code + ": " + res.path("header").path("resultMsg").asString(""));
        }
        JsonNode body = res.path("body");
        JsonNode item = body.path("items").path("item");
        List<JsonNode> items = new ArrayList<>();
        if (item.isArray()) {
            item.forEach(items::add);
        } else if (item.isObject()) {
            items.add(item);
        }
        return new Page(items, body.path("totalCount").asInt(0));
    }

    static ListingDraft toDraft(JsonNode it) {
        String usage = Stream.of("cltrUsgLclsCtgrNm", "cltrUsgMclsCtgrNm", "cltrUsgSclsCtgrNm", "onbidCltrNm")
                .map(f -> it.path(f).asString("")).collect(Collectors.joining(" "));
        boolean villa = usage.contains("다세대") || usage.contains("연립") || usage.contains("빌라");
        String mngNo = it.path("cltrMngNo").asString("");
        if (!villa || mngNo.isBlank() || CANCELLED.equals(it.path("pbctStatCd").asString(""))) {
            return null;
        }
        String name = it.path("onbidCltrNm").asString("온비드 물건");
        boolean share = "Y".equals(it.path("alcYn").asString(""));
        String address = Stream.of("lctnSdnm", "lctnSggnm", "lctnEmdNm").map(f -> it.path(f).asString(""))
                .filter(s -> !s.isBlank()).collect(Collectors.joining(" "));
        double area = it.path("bldSqms").asDouble(0);
        return ListingDraft.builder()
                .externalId(mngNo + "-" + it.path("pbctCdtnNo").asString(""))
                .title("[공매]" + (share ? "[지분] " : " ") + name)
                .umdNm(emptyToNull(it.path("lctnEmdNm").asString("")))
                .address(address.isBlank() ? null : address)
                .exclusiveArea(area > 0 ? BigDecimal.valueOf(area) : null)
                .askingPrice(lowestBidManwon(it))
                .url(DETAIL_URL)
                .closesAt(parseBidTime(it.path("cltrBidEndDt").asString("")))
                .build();
    }

    /** 최저입찰가(원, "비공개"일 수 있음)를 만원으로. 없으면 감정평가금액. */
    static Long lowestBidManwon(JsonNode it) {
        String digits = it.path("lowstBidPrcIndctCont").asString("").replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) {
            return Long.parseLong(digits) / 10_000;
        }
        long appraisal = it.path("apslEvlAmt").asLong(0);
        return appraisal > 0 ? appraisal / 10_000 : null;
    }

    static OffsetDateTime parseBidTime(String v) {
        if (v == null || v.length() < 12) {
            return null;
        }
        try {
            return LocalDateTime.parse(v.substring(0, 12), BID_TIME).atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime();
        } catch (DateTimeParseException e) {
            log.debug("온비드 입찰종료일시 해석 실패: {}", v);
            return null;
        }
    }

    private static String emptyToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
