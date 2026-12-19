package com.villainsight.chat.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ServiceDataQueryTest {

    @Test
    void 정렬_필터_필드는_허용_목록에서만_SQL_식으로_바꾼다() {
        assertThat(ServiceDataQuery.expression("total")).isEqualTo("s.total");
        assertThat(ServiceDataQuery.expression("rent_yield")).isEqualTo("m.\"RENT_YIELD\"");
        assertThat(ServiceDataQuery.expression("RENT_YIELD_score")).isEqualTo("m.\"RENT_YIELD_score\"");
        assertThatThrownBy(() -> ServiceDataQuery.expression("total; DROP TABLE region"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 항목마다_원값과_백분위_필드가_있다() {
        assertThat(ServiceDataQuery.regionFields()).contains("median_price", "PUBLIC_PRICE_RATIO", "SUBWAY_WALK_score");
    }
}
