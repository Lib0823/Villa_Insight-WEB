package com.villainsight.rule.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LoanPolicyTest {

    private final LoanPolicy policy = new LoanPolicy();

    @Test
    void 규제지역_무주택_LTV_40퍼센트_가격대별_한도() {
        assertThat(policy.terms(30_000, true, 0, false).maxLoan()).isEqualTo(12_000);
        // 15억 이하 한도 6억: 15억 × 40% = 6억
        assertThat(policy.terms(150_000, true, 0, false).maxLoan()).isEqualTo(60_000);
        // 15~25억 4억
        assertThat(policy.terms(200_000, true, 0, false).maxLoan()).isEqualTo(40_000);
        // 25억 초과 2억
        assertThat(policy.terms(300_000, true, 0, false).maxLoan()).isEqualTo(20_000);
    }

    @Test
    void 규제지역_생애최초_70퍼센트와_2주택_이상_불가() {
        assertThat(policy.terms(50_000, true, 0, true).maxLoan()).isEqualTo(35_000);
        assertThat(policy.terms(50_000, true, 2, false).maxLoan()).isZero();
    }
}
