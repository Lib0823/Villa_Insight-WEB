package com.villainsight.price;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OfficialPriceImporterTest {

    private static final String HEADER = "\uFEFF\"기준연도\",\"기준월\",\"법정동코드\",\"도로명주소\",\"시도\",\"시군구\",\"읍면\",\"동리\","
            + "\"특수지코드\",\"본번\",\"부번\",\"특수지명\",\"단지명\",\"동명\",\"호명\",\"전용면적\",\"공시가격\",\"단지코드\",\"동코드\","
            + "\"호코드\",\"건축물대장PK\"";

    @Test
    void 실거래_지번_형식으로_바꿔_읽는다() {
        var col = OfficialPriceImporter.header(HEADER);
        var row = OfficialPriceImporter.toRow(OfficialPriceImporter.split(
                "\"2026\",\"01\",\"1162010100\",\"서울특별시 관악구 ...\",\"서울특별시\",\"관악구\",\"\",\"봉천동\",\"0\",\"281\","
                        + "\"66\",\"\",\"삼성하우징\",\"B\",\"201\",\"42.55\",\"150000000\",\"3\",\"1\",\"1\",\"1\""), col);
        assertThat(row).containsExactly(2026, "11620", "봉천동", "281-66", "삼성하우징", "B", "201",
                new BigDecimal("42.55"), 150_000_000L);
    }

    @Test
    void 부번이_0이면_본번만() {
        var col = OfficialPriceImporter.header(HEADER);
        var row = OfficialPriceImporter.toRow(OfficialPriceImporter.split(
                "\"2026\",\"01\",\"1111010100\",\"\",\"서울특별시\",\"종로구\",\"\",\"청운동\",\"0\",\"1\",\"0\",\"\",\"\",\"1\","
                        + "\"111\",\"187.49\",\"990000000\",\"3\",\"1\",\"1\",\"1\""), col);
        assertThat(row[3]).isEqualTo("1");
        assertThat(row[4]).isNull();
    }
}
