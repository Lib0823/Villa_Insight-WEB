package com.villainsight.common.config;

import java.util.List;

/** 서울 25개 구의 시군구 코드 (법정동코드 앞 5자리). */
public final class SeoulDistricts {

    public static final List<String> CODES = List.of(
            "11110", "11140", "11170", "11200", "11215", "11230", "11260", "11290", "11305",
            "11320", "11350", "11380", "11410", "11440", "11470", "11500", "11530", "11545",
            "11560", "11590", "11620", "11650", "11680", "11710", "11740");

    private SeoulDistricts() {
    }
}
