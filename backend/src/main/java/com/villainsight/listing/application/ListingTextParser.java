package com.villainsight.listing.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 사람이 다른 사이트(네이버부동산·직방·법원경매정보 등) 매물 화면에서 복사해 붙인 글과 링크를 읽어 등록 양식을 채운다.
 * 링크 주소의 페이지는 가져오지 않는다(자동 수집 안 함). 사용자가 붙인 글에서만 값을 뽑고, 사용자가 확인한 뒤 저장한다.
 */
@Component
public class ListingTextParser {

    public record Draft(String address, String buildingName, BigDecimal exclusiveArea, Integer floor, Integer buildYear,
                        Long askingPrice, String url, String site, String auctionCaseNo, Long appraisalPrice,
                        Long minimumBidPrice, String memo) {
    }

    private static final Pattern URL = Pattern.compile("https?://\\S+");
    private static final Pattern CASE_NO = Pattern.compile("(20\\d{2})\\s*타경\\s*(\\d{1,7})");
    private static final String MONEY = "((?:\\d[\\d,]*\\s*억)?\\s*(?:\\d[\\d,]*\\s*(?:만|천만)?)?\\s*원?)";
    private static final Pattern APPRAISAL = Pattern.compile("감정\\s*(?:평가액|가)\\s*[:：]?\\s*" + MONEY);
    private static final Pattern MIN_BID = Pattern.compile("최저\\s*(?:매각)?\\s*(?:가격|가)\\s*[:：]?\\s*" + MONEY);
    private static final Pattern SALE_PRICE = Pattern.compile("(?:매매가?|가격|매도가|호가)\\s*[:：]?\\s*" + MONEY);
    private static final Pattern ANY_EOK = Pattern.compile("(\\d[\\d,]*\\s*억\\s*(?:\\d[\\d,]*\\s*(?:만|천만)?)?)");
    private static final Pattern EXCLUSIVE = Pattern.compile("전용(?:면적)?\\s*[:：]?\\s*(\\d+(?:\\.\\d+)?)\\s*(㎡|m²|m2|평)");
    private static final Pattern AREA_PAIR = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:㎡|m²|m2)?\\s*/\\s*(\\d+(?:\\.\\d+)?)\\s*(?:㎡|m²|m2)");
    private static final Pattern FLOOR = Pattern.compile("(?<![\\d/])(지하\\s*)?(\\d{1,2})\\s*층(?!\\s*건물)");
    private static final Pattern FLOOR_PAIR = Pattern.compile("(?<!\\d)(B?\\d{1,2}|저|중|고)\\s*/\\s*(\\d{1,2})\\s*층");
    private static final Pattern BUILD_YEAR = Pattern.compile(
            "(?:사용승인(?:일)?|준공(?:년도|연도|일)?|건축(?:년도|연도))\\s*[:：]?\\s*((?:19|20)\\d{2})");
    private static final Pattern JIBUN_ADDRESS = Pattern.compile(
            "((?:서울(?:특별시|시)?\\s*)?[가-힣]+구\\s+[가-힣0-9]+동\\d*가?\\s+(?:산\\s*)?\\d+(?:-\\d+)?)");
    private static final Pattern ROAD_ADDRESS = Pattern.compile(
            "((?:서울(?:특별시|시)?\\s*)?[가-힣]+구\\s+[가-힣0-9]+(?:로|길)\\s*\\d+(?:-\\d+)?)");
    private static final Pattern BUILDING = Pattern.compile("([가-힣A-Za-z0-9]+(?:빌라|빌|맨션|하우스|캐슬|파크|타운|팰리스|아트빌|힐|빌리지|그린|하이츠))");

    public Draft parse(String text, String urlInput) {
        String t = text == null ? "" : text.replace('\u00a0', ' ');
        String url = urlInput != null && !urlInput.isBlank() ? urlInput.trim() : find(URL, t, 0).orElse(null);
        String site = site(url, t);

        String caseNo = null;
        Matcher cm = CASE_NO.matcher(t);
        if (cm.find()) {
            caseNo = cm.group(1) + "타경" + cm.group(2);
        }
        Long appraisal = find(APPRAISAL, t, 1).map(ListingTextParser::money).orElse(null);
        Long minBid = find(MIN_BID, t, 1).map(ListingTextParser::money).orElse(null);
        Long price = caseNo != null && minBid != null ? minBid
                : find(SALE_PRICE, t, 1).map(ListingTextParser::money)
                        .or(() -> find(ANY_EOK, t, 1).map(ListingTextParser::money)).orElse(null);

        String address = find(JIBUN_ADDRESS, t, 1).or(() -> find(ROAD_ADDRESS, t, 1))
                .map(a -> a.replaceAll("\\s+", " ").trim()).orElse(null);

        StringBuilder memo = new StringBuilder();
        if (site != null) {
            memo.append(site).append("에서 붙여넣음");
        }
        if (caseNo != null) {
            memo.append(memo.isEmpty() ? "" : ". ").append("사건번호 ").append(caseNo);
            if (appraisal != null) {
                memo.append(", 감정가 ").append(appraisal).append("만원");
            }
            if (minBid != null) {
                memo.append(", 최저가 ").append(minBid).append("만원");
            }
        }
        return new Draft(address, find(BUILDING, t, 1).orElse(null), area(t), floor(t),
                find(BUILD_YEAR, t, 1).map(Integer::valueOf).orElse(null), price, url, site, caseNo, appraisal, minBid,
                memo.isEmpty() ? null : memo.toString());
    }

    static String site(String url, String text) {
        String s = (url == null ? "" : url) + " " + text;
        if (s.contains("courtauction") || CASE_NO.matcher(text).find()) {
            return "법원경매정보";
        }
        if (s.contains("land.naver")) {
            return "네이버부동산";
        }
        if (s.contains("zigbang")) {
            return "직방";
        }
        if (s.contains("dabangapp")) {
            return "다방";
        }
        if (s.contains("kbland")) {
            return "KB부동산";
        }
        if (s.contains("onbid")) {
            return "온비드";
        }
        return url == null ? null : "링크";
    }

    /** "3억 2,000만", "32,000만원", "3억", "4천만" → 만원. */
    static Long money(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.replace(",", "").replace(" ", "").replace("원", "");
        if (s.isEmpty()) {
            return null;
        }
        long total = 0;
        Matcher eok = Pattern.compile("(\\d+)억").matcher(s);
        if (eok.find()) {
            total += Long.parseLong(eok.group(1)) * 10000;
            s = s.substring(eok.end());
        }
        Matcher cheon = Pattern.compile("^(\\d+)천만").matcher(s);
        Matcher man = Pattern.compile("^(\\d+)만?").matcher(s);
        if (cheon.find()) {
            total += Long.parseLong(cheon.group(1)) * 1000;
        } else if (man.find()) {
            long v = Long.parseLong(man.group(1));
            // 숫자만 길게 쓰인 원 단위(예: 320000000)는 만원으로 바꾼다.
            total += !s.contains("만") && v >= 10_000_000 ? v / 10000 : v;
        }
        return total > 0 ? total : null;
    }

    static BigDecimal area(String t) {
        Matcher m = EXCLUSIVE.matcher(t);
        if (m.find()) {
            BigDecimal v = new BigDecimal(m.group(1));
            return "평".equals(m.group(2)) ? v.multiply(new BigDecimal("3.305785")).setScale(2, RoundingMode.HALF_UP) : v;
        }
        // 네이버부동산 "공급/전용" 표기: 59.5/42.1㎡ → 전용은 뒤쪽(작은 값)
        Matcher p = AREA_PAIR.matcher(t);
        if (p.find()) {
            BigDecimal a = new BigDecimal(p.group(1));
            BigDecimal b = new BigDecimal(p.group(2));
            return a.min(b);
        }
        return null;
    }

    static Integer floor(String t) {
        Matcher p = FLOOR_PAIR.matcher(t);
        if (p.find()) {
            String f = p.group(1);
            if (f.startsWith("B")) {
                return -Integer.parseInt(f.substring(1));
            }
            if (f.chars().allMatch(Character::isDigit)) {
                return Integer.parseInt(f);
            }
            return null;
        }
        Matcher m = FLOOR.matcher(t);
        if (m.find()) {
            int v = Integer.parseInt(m.group(2));
            return m.group(1) != null ? -v : v;
        }
        return null;
    }

    /** 첫 매치의 그룹. 금액·주소처럼 숫자가 있어야 하는 패턴은 빈 매치(숫자 없음)를 건너뛴다. 건물명은 숫자가 없어도 된다. */
    private static Optional<String> find(Pattern p, String t, int group) {
        Matcher m = p.matcher(t);
        while (m.find()) {
            String g = m.group(group);
            if (g == null || g.isBlank()) {
                continue;
            }
            if (p == BUILDING || g.chars().anyMatch(Character::isDigit)) {
                return Optional.of(g.trim());
            }
        }
        return Optional.empty();
    }
}
