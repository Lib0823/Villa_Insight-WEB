package com.villainsight.score.domain;

public record Penalty(String code, String label, double points) {

    public static final Penalty REDEVELOPMENT = new Penalty("REDEVELOPMENT",
            "조합설립 뒤 정비구역이 동 면적의 30% 이상", 110);
    public static final Penalty ALREADY_RISEN = new Penalty("ALREADY_RISEN",
            "최근 12개월 상승률 시·도 상위 10% (이미 오른 곳)", 55);
}
