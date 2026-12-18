package com.villainsight.listing.analysis;

/** 시뮬레이션에서 바꿔 볼 수 있는 값. null 이면 기본값(호가, 정책 LTV, 동 시세)을 쓴다. 금액은 만 원. */
public record SimulationRequest(Long price, Double ltvPercent, Double interestRate, Long rentDeposit, Long monthlyRent,
                                Double annualAppreciation) {

    public static SimulationRequest defaults() {
        return new SimulationRequest(null, null, null, null, null, null);
    }
}
