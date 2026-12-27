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
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
 * <p>부동산 매각 물건 중 다세대·연립·도시형생활주택(빌라)만 남긴다. 수의계약 가능 여부(pvctTrgtYn)가 필수라
 * N(일반 입찰)과 Y(수의계약 가능)를 둘 다 받는다. 응답엔 지난 회차도 섞여 있어, 마감 전 회차가 있거나 수의계약이
 * 가능한 물건만 지금 살 수 있는 매물로 넘긴다.
 */
@Slf4j
@RequiredArgsConstructor
public class OnbidListingAdapter implements ListingSourceAdapter {

    static final String PATH = "/B010003/OnbidRlstListSrvc2/getRlstCltrList2";
    /** 불용품(0004)을 뺀 재산유형 전부: 압류, 국유, 기타일반, 공유, 금융권담보, 유입, 수탁, 공공개발, 파산. */
    static final String PROPERTY_TYPES = "0007,0010,0005,0002,0003,0006,0008,0011,0013";
    private static final String SALE = "0001";
    private static final String CANCELLED = "0012";
    private static final String PRIVATE_CONTRACT = "0009";
    private static final Set<String> VILLA_CATEGORIES = Set.of("다세대주택", "연립주택", "빌라", "도시형생활주택");
    private static final Pattern UNIT = Pattern.compile("(?<![0-9A-Za-z])(B|지하\\s?)?([0-9]{1,4})호");
    private static final Pattern FLOOR = Pattern.compile("(?<![0-9])제?([0-9]{1,2})층");
    private static final Pattern BASEMENT_FLOOR = Pattern.compile("지하\\s?([0-9]{1,2})?\\s?층");
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int PAGE_SIZE = 100;
    /** 서울만 해도 일반 입찰 2,600건 남짓(26쪽). 넉넉히 두되 끝없이 돌지는 않게. */
    private static final int MAX_PAGES = 80;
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
        // 같은 물건이 공매 회차마다 한 줄씩 온다. 물건관리번호마다 회차를 모은 뒤 지금 살 수 있는 회차 하나를 고른다.
        Map<String, List<JsonNode>> rounds = new LinkedHashMap<>();
        for (String sido : sidoNames) {
            for (String privateContract : List.of("N", "Y")) {
                for (int page = 1; page <= MAX_PAGES; page++) {
                    Page result = page(sido, privateContract, page);
                    for (JsonNode it : result.items()) {
                        String mngNo = it.path("cltrMngNo").asString("");
                        if (!mngNo.isBlank()) {
                            rounds.computeIfAbsent(mngNo, k -> new ArrayList<>()).add(it);
                        }
                    }
                    if (result.items().isEmpty() || page * PAGE_SIZE >= result.totalCount()) {
                        break;
                    }
                }
            }
        }
        OffsetDateTime now = OffsetDateTime.now(SEOUL);
        return rounds.values().stream().map(r -> pick(r, now)).filter(d -> d != null).toList();
    }

    @Override
    public boolean snapshot() {
        return true;
    }

    /**
     * 한 물건의 회차들 중 지금 살 수 있는 것: 아직 마감 전인 가장 이른 입찰 회차, 없으면 수의계약 가능 회차
     * (유찰 뒤 마지막 최저가로 선착순 계약 가능, 마감일 없음). 둘 다 없으면(입찰 마감·취소) 뺀다.
     */
    static ListingDraft pick(List<JsonNode> rounds, OffsetDateTime now) {
        JsonNode upcoming = null;
        OffsetDateTime upcomingClose = null;
        JsonNode privateContract = null;
        for (JsonNode it : rounds) {
            String status = it.path("pbctStatCd").asString("");
            if (CANCELLED.equals(status)) {
                continue;
            }
            OffsetDateTime close = parseBidTime(it.path("cltrBidEndDt").asString(""));
            if (close != null && close.isAfter(now) && (upcomingClose == null || close.isBefore(upcomingClose))) {
                upcoming = it;
                upcomingClose = close;
            }
            if (PRIVATE_CONTRACT.equals(status)) {
                privateContract = it;
            }
        }
        if (upcoming != null) {
            return toDraft(upcoming, false);
        }
        return privateContract == null ? null : toDraft(privateContract, true);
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
        return toDraft(it, PRIVATE_CONTRACT.equals(it.path("pbctStatCd").asString("")));
    }

    static ListingDraft toDraft(JsonNode it, boolean privateContract) {
        String mngNo = it.path("cltrMngNo").asString("");
        if (!isVilla(it) || mngNo.isBlank() || CANCELLED.equals(it.path("pbctStatCd").asString(""))) {
            return null;
        }
        String name = it.path("onbidCltrNm").asString("온비드 물건");
        boolean share = "Y".equals(it.path("alcYn").asString(""));
        String address = Stream.of("lctnSdnm", "lctnSggnm", "lctnEmdNm").map(f -> it.path(f).asString(""))
                .filter(s -> !s.isBlank()).collect(Collectors.joining(" "));
        double area = it.path("bldSqms").asDouble(0);
        String tag = privateContract ? "[공매·수의계약]" : "[공매]";
        return ListingDraft.builder()
                .externalId(mngNo)
                .title(tag + (share ? "[지분] " : " ") + name.trim() + " · 물건번호 " + mngNo)
                .sggCd(pnuSgg(it.path("ltnoPnu").asString("")))
                .umdNm(emptyToNull(it.path("lctnEmdNm").asString("")))
                .jibun(pnuJibun(it.path("ltnoPnu").asString("")))
                .address(address.isBlank() ? null : address)
                .exclusiveArea(area > 0 ? BigDecimal.valueOf(area) : null)
                .floor(floorOf(name))
                .askingPrice(lowestBidManwon(it))
                .url(DETAIL_URL)
                .closesAt(privateContract ? null : parseBidTime(it.path("cltrBidEndDt").asString("")))
                .build();
    }

    /** 다세대·연립·도시형생활주택(빌라). 오피스텔·상가는 이름에 다세대가 들어가도 뺀다. */
    static boolean isVilla(JsonNode it) {
        String category = it.path("cltrUsgSclsCtgrNm").asString("");
        if (VILLA_CATEGORIES.contains(category)) {
            return true;
        }
        if (category.contains("오피스텔") || category.contains("근린")) {
            return false;
        }
        String usage = Stream.of("cltrUsgLclsCtgrNm", "cltrUsgMclsCtgrNm", "onbidCltrNm")
                .map(f -> it.path(f).asString("")).collect(Collectors.joining(" "));
        return usage.contains("다세대") || usage.contains("연립") || usage.contains("빌라");
    }

    /**
     * 물건명의 "제2층"이나 "302호"에서 층. 지하는 음수(B01호·B001호·지하층 1호·지하1층 102호 → -1,
     * 지하2층·B201호 → -2)로, "지하"가 있거나 호수가 B로 시작하면 항상 음수다. 못 읽으면 null.
     */
    static Integer floorOf(String name) {
        if (name == null) {
            return null;
        }
        Integer basement = basementFloorOf(name);
        if (basement != null) {
            return basement;
        }
        Matcher stated = FLOOR.matcher(name);
        if (stated.find()) {
            return Integer.parseInt(stated.group(1));
        }
        Matcher m = UNIT.matcher(name);
        Integer floor = null;
        while (m.find()) {
            String unit = m.group(2);
            if (unit.length() >= 3) {
                floor = Integer.parseInt(unit.substring(0, unit.length() - 2));
            }
        }
        return floor;
    }

    /**
     * 지하 표기가 있으면 음수 층, 없으면 null. "지하N층"을 먼저 보고, 없으면 B·지하가 붙은 호수,
     * 그것도 없으면 마지막 호수의 앞자리(0이거나 두 자리 호수면 지하 1층)로 읽는다.
     */
    private static Integer basementFloorOf(String name) {
        Matcher stated = BASEMENT_FLOOR.matcher(name);
        if (stated.find()) {
            return stated.group(1) == null ? -1 : -Math.max(1, Integer.parseInt(stated.group(1)));
        }
        Matcher m = UNIT.matcher(name);
        String unit = null;
        boolean prefixed = false;
        while (m.find()) {
            if (m.group(1) != null || !prefixed) {
                unit = m.group(2);
                prefixed |= m.group(1) != null;
            }
        }
        if (!prefixed && !name.contains("지하")) {
            return null;
        }
        int level = unit != null && unit.length() >= 3 ? Integer.parseInt(unit.substring(0, unit.length() - 2)) : 1;
        return -Math.max(1, level);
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
        if (v.startsWith("2999")) {
            // 일정 미정 회차는 2999년으로 온다.
            return null;
        }
        try {
            return LocalDateTime.parse(v.substring(0, 12), BID_TIME).atZone(SEOUL).toOffsetDateTime();
        } catch (DateTimeParseException e) {
            log.debug("온비드 입찰종료일시 해석 실패: {}", v);
            return null;
        }
    }

    /** 지번 PNU(19자리: 법정동 10, 산 여부 1, 본번 4, 부번 4)의 시군구 코드. */
    static String pnuSgg(String pnu) {
        return pnu != null && pnu.length() == 19 ? pnu.substring(0, 5) : null;
    }

    /** 지번 PNU 를 "본번-부번"(산이면 앞에 "산 ")으로. */
    static String pnuJibun(String pnu) {
        if (pnu == null || pnu.length() != 19 || !pnu.chars().allMatch(Character::isDigit)) {
            return null;
        }
        int main = Integer.parseInt(pnu.substring(11, 15));
        int sub = Integer.parseInt(pnu.substring(15, 19));
        String prefix = pnu.charAt(10) == '2' ? "산 " : "";
        return prefix + main + (sub > 0 ? "-" + sub : "");
    }

    private static String emptyToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
