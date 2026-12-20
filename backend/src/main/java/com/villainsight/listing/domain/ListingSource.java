package com.villainsight.listing.domain;

/** 매물 출처. 중개업소 호가 매물은 합법적 공식 소스가 없어 자동 수집하지 않는다. */
public enum ListingSource {
    ONBID("온비드 공매", true),
    TRADE("신규 실거래 (호가 아님, 참고용)", true),
    LH("LH 공고", true),
    MANUAL("내 매물", false),
    CLIP("클립", false),
    AUCTION("법원경매 (붙여넣기)", false),
    BUILDING("실거래 건물 (호가 아님, 최근 거래가 기준)", false);

    private final String label;
    private final boolean automatic;

    ListingSource(String label, boolean automatic) {
        this.label = label;
        this.automatic = automatic;
    }

    public String label() {
        return label;
    }

    public boolean automatic() {
        return automatic;
    }
}
