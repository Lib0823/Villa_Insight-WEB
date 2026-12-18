package com.villainsight.listing.analysis;

import java.util.List;

/** 빌라 점수(100점): 가격 25, 리스크 25, 팔기 쉬운 정도 20, 수익 15, 입지 15. */
public record VillaScore(double total, List<Component> components) {

    public record Component(String code, String label, double points, double max, String detail) {
    }
}
