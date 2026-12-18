package com.villainsight.trade.domain;

/** 실거래 종류. 국토부 실거래가 API 하나가 종류 하나에 대응한다. */
public enum TradeKind {
    VILLA_SALE("연립다세대 매매", false),
    VILLA_RENT("연립다세대 전월세", true),
    APT_SALE("아파트 매매", false),
    OFFICETEL_SALE("오피스텔 매매", false),
    OFFICETEL_RENT("오피스텔 전월세", true);

    private final String label;
    private final boolean rent;

    TradeKind(String label, boolean rent) {
        this.label = label;
        this.rent = rent;
    }

    public String label() {
        return label;
    }

    public boolean isRent() {
        return rent;
    }
}
