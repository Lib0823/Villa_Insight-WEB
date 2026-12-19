package com.villainsight.listing.analysis;

/** 시뮬레이션에서 바꿔 볼 수 있는 값. null 이면 기본값(호가, 정책 LTV, 동 시세)을 쓴다. 금액은 만 원. */
public record SimulationRequest(Long price, Double ltvPercent, Double interestRate, Long rentDeposit, Long monthlyRent,
                                Double annualAppreciation, Boolean gap) {

    public static SimulationRequest defaults() {
        return new SimulationRequest(null, null, null, null, null, null, null);
    }

    /** 전세 끼고 사기(갭투자): 매수와 동시에 전세 세입자를 들이고 대출은 쓰지 않는다. */
    public boolean gapMode() {
        return Boolean.TRUE.equals(gap);
    }
}
