package com.villainsight.zone.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class NoticeCategoryTest {

    @Test
    void classifiesByTitleThenBody() {
        assertThat(NoticeCategory.classify("토지거래계약에 관한 허가구역 지정 공고", "")).contains(NoticeCategory.LAND_PERMIT);
        assertThat(NoticeCategory.classify("신당10구역 정비구역 지정 및 정비계획 결정 고시", ""))
                .contains(NoticeCategory.ZONE_DESIGNATION);
        assertThat(NoticeCategory.classify("○○ 공고", "모아타운 관리지역 지정 고시입니다"))
                .contains(NoticeCategory.MOA_TOWN);
        assertThat(NoticeCategory.classify("도로 확장 열람공고", "도로 구조 개선")).isEmpty();
    }

    @Test
    void releaseWinsOverDesignation() {
        assertThat(NoticeCategory.classify("○○ 정비구역 해제 및 정비계획 결정 고시", ""))
                .contains(NoticeCategory.ZONE_RELEASE);
    }

    @Test
    void extractsPeriodAndRightsBaseDate() {
        var period = NoticeText.period("지정기간 : 2026. 8. 31. ~ 2027. 8. 30. (1년)").orElseThrow();
        assertThat(period[0]).isEqualTo(LocalDate.of(2026, 8, 31));
        assertThat(period[1]).isEqualTo(LocalDate.of(2027, 8, 30));
        assertThat(NoticeText.rightsBaseDate("권리산정기준일 : 2026년 3월 5일")).contains(LocalDate.of(2026, 3, 5));
        assertThat(NoticeText.period("날짜 없음")).isEmpty();
    }
}
