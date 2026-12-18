package com.villainsight.zone.domain;

import java.util.List;
import java.util.Optional;

/**
 * 빌라 투자에 걸리는 고시·공고 종류. 제목·본문 키워드로 분류하고, 위에 있는 것이 먼저 잡힌다.
 * 어느 것에도 안 걸리는 고시(도로 확장, 행사 모집 등)는 저장하지 않는다.
 */
public enum NoticeCategory {
    LAND_PERMIT("토지거래허가", List.of("토지거래허가", "토지거래계약에관한허가", "토지거래계약허가")),
    RIGHTS_BASE_DATE("권리산정기준일", List.of("권리산정기준일")),
    FAST_TRACK("신속통합기획", List.of("신속통합기획", "신통기획")),
    MOA_TOWN("모아타운", List.of("모아타운", "소규모주택정비관리지역", "관리지역지정")),
    ZONE_DESIGNATION("정비구역 지정·변경", List.of("정비구역지정", "정비구역변경", "정비계획결정", "정비계획수립",
            "정비구역및정비계획", "재정비촉진", "주택재개발", "재건축정비", "재개발정비", "공공재개발", "가로주택정비",
            "소규모재건축", "도시정비형재개발")),
    ZONE_RELEASE("정비구역 해제", List.of("정비구역해제", "정비구역등해제", "정비예정구역해제"));

    private final String label;
    private final List<String> keywords;

    NoticeCategory(String label, List<String> keywords) {
        this.label = label;
        this.keywords = keywords;
    }

    public String label() {
        return label;
    }

    /** 제목을 먼저 보고, 제목으로 못 가르면 본문 앞부분을 본다. 해제는 지정보다 먼저 확인한다. */
    public static Optional<NoticeCategory> classify(String title, String contents) {
        String t = squash(title);
        Optional<NoticeCategory> byTitle = match(t);
        if (byTitle.isPresent()) {
            return byTitle;
        }
        String body = squash(contents);
        return match(body.length() > 400 ? body.substring(0, 400) : body);
    }

    private static Optional<NoticeCategory> match(String text) {
        if (text.isEmpty()) {
            return Optional.empty();
        }
        if (ZONE_RELEASE.keywords.stream().anyMatch(text::contains)) {
            return Optional.of(ZONE_RELEASE);
        }
        for (NoticeCategory c : values()) {
            if (c != ZONE_RELEASE && c.keywords.stream().anyMatch(text::contains)) {
                return Optional.of(c);
            }
        }
        return Optional.empty();
    }

    static String squash(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "");
    }
}
