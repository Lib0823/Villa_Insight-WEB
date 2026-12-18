package com.villainsight.rule.domain;

/** 시군구의 규제 상태. */
public record RegulatedArea(String sggCd, String sggNm, boolean adjusted, boolean overheated, boolean landPermit) {

    public static RegulatedArea none(String sggCd) {
        return new RegulatedArea(sggCd, null, false, false, false);
    }

    public String label() {
        return adjusted ? "조정대상지역" : "비조정지역";
    }
}
