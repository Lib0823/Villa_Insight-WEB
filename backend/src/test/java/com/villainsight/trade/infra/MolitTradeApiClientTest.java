package com.villainsight.trade.infra;

import static org.assertj.core.api.Assertions.assertThat;

import com.villainsight.trade.domain.TradeKind;
import com.villainsight.trade.domain.TradeRecord;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class MolitTradeApiClientTest {

    private static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <response>
              <header><resultCode>000</resultCode><resultMsg>OK</resultMsg></header>
              <body>
                <items>
                  <item>
                    <buildYear>2015</buildYear><cdealDay>25.03.02</cdealDay><cdealType>O</cdealType>
                    <dealAmount>  23,500</dealAmount><dealDay>7</dealDay><dealMonth>2</dealMonth><dealYear>2025</dealYear>
                    <dealingGbn>중개거래</dealingGbn><excluUseAr>39.6000</excluUseAr><floor>3</floor>
                    <houseType>다세대</houseType><jibun>123-4</jibun><landAr>20.1</landAr>
                    <mhouseNm>행복빌라</mhouseNm><sggCd>11620</sggCd><umdNm>봉천동</umdNm>
                  </item>
                </items>
                <numOfRows>100</numOfRows><pageNo>1</pageNo><totalCount>1</totalCount>
              </body>
            </response>""";

    @Test
    void parsesRowHouseTradeXml() {
        var page = PublicDataXml.parse(XML);
        assertThat(page.totalCount()).isEqualTo(1);

        TradeRecord r = MolitTradeApiClient.toRecord(TradeKind.VILLA_SALE, "11620", page.items().get(0));

        assertThat(r.buildingName()).isEqualTo("행복빌라");
        assertThat(r.price()).isEqualTo(23_500L);
        assertThat(r.exclusiveArea()).isEqualByComparingTo(new BigDecimal("39.6"));
        assertThat(r.dealDate()).isEqualTo(LocalDate.of(2025, 2, 7));
        assertThat(r.cancelled()).isTrue();
        assertThat(r.cancelDate()).isEqualTo(LocalDate.of(2025, 3, 2));
        assertThat(r.deposit()).isNull();
    }

    @Test
    void cancellationReportKeepsSameDedupKey() {
        var item = PublicDataXml.parse(XML).items().get(0);
        TradeRecord cancelled = MolitTradeApiClient.toRecord(TradeKind.VILLA_SALE, "11620", item);
        TradeRecord original = cancelled.toBuilder().cancelled(false).cancelDate(null)
                .exclusiveArea(new BigDecimal("39.60")).build();

        assertThat(cancelled.dedupKey()).isEqualTo(original.dedupKey());
        assertThat(cancelled.toBuilder().floor(4).build().dedupKey()).isNotEqualTo(original.dedupKey());
    }
}
