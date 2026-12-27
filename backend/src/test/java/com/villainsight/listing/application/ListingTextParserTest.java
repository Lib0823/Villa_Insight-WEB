package com.villainsight.listing.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ListingTextParserTest {

    private final ListingTextParser parser = new ListingTextParser();

    @Test
    void readsNaverStyleListing() {
        var d = parser.parse("""
                https://new.land.naver.com/houses?articleNo=2512345678
                매매 2억 3,500
                관악구 봉천동 862-1 에그옐로우
                59.5/42.1㎡, 3/5층, 남향
                사용승인 2006.08.08
                """, null);

        assertThat(d.site()).isEqualTo("네이버부동산");
        assertThat(d.url()).startsWith("https://new.land.naver.com");
        assertThat(d.askingPrice()).isEqualTo(23500L);
        assertThat(d.address()).isEqualTo("관악구 봉천동 862-1");
        assertThat(d.exclusiveArea()).isEqualByComparingTo("42.1");
        assertThat(d.floor()).isEqualTo(3);
        assertThat(d.buildYear()).isEqualTo(2006);
    }

    @Test
    void readsCourtAuctionWithMinimumBidAsPrice() {
        var d = parser.parse("""
                서울중앙지방법원 2025타경 12345
                소재지 서울특별시 관악구 신림동 1422-5 ○○빌라 제2층 제201호
                감정평가액 320,000,000원 최저매각가격 256,000,000원
                전용면적 45.6㎡
                """, "");

        assertThat(d.site()).isEqualTo("법원경매정보");
        assertThat(d.auctionCaseNo()).isEqualTo("2025타경12345");
        assertThat(d.appraisalPrice()).isEqualTo(32000L);
        assertThat(d.minimumBidPrice()).isEqualTo(25600L);
        assertThat(d.askingPrice()).isEqualTo(25600L);
        assertThat(d.address()).isEqualTo("서울특별시 관악구 신림동 1422-5");
        assertThat(d.exclusiveArea()).isEqualByComparingTo("45.6");
        assertThat(d.floor()).isEqualTo(2);
        assertThat(d.memo()).contains("사건번호 2025타경12345");
    }

    @Test
    void convertsMoneyAndPyeong() {
        assertThat(ListingTextParser.money("3억")).isEqualTo(30000L);
        assertThat(ListingTextParser.money("1억 2천만")).isEqualTo(12000L);
        assertThat(ListingTextParser.money("18,500만원")).isEqualTo(18500L);
        assertThat(ListingTextParser.area("전용 12평")).isEqualByComparingTo(new BigDecimal("39.67"));
        assertThat(ListingTextParser.floor("B1/4층")).isEqualTo(-1);
    }

    @Test
    void readsDecimalEokAndCheonBaekPrices() {
        assertAskingPrice("매매 2.5억", 25000L);
        assertAskingPrice("매매 2.35억", 23500L);
        assertAskingPrice("매매 1억 2천", 12000L);
        assertAskingPrice("매매 1억2천", 12000L);
        assertAskingPrice("매매 2억 3천 500만", 23500L);
        assertAskingPrice("매매 2억 3천5백만원", 23500L);
        assertAskingPrice("매매 3억 5백", 30500L);
        assertAskingPrice("매매 9천", 9000L);
        assertAskingPrice("매매가격 9,500만원", 9500L);
        assertAskingPrice("2.5억 급매", 25000L);
    }

    @Test
    void keepsPricesThatWereAlreadyReadCorrectly() {
        assertAskingPrice("매매 2억 3,500", 23500L);
        assertAskingPrice("매매 3억", 30000L);
        assertAskingPrice("매매 3억 500", 30500L);
        assertAskingPrice("매매가 3억 2,000만", 32000L);
        assertAskingPrice("매매 1억 2천만", 12000L);
        assertAskingPrice("매매 32,000만원", 32000L);
        assertAskingPrice("호가 4천만", 4000L);
        assertAskingPrice("매매가 235,000,000원", 23500L);
    }

    @Test
    void ignoresNumberWithUnitAfterPrice() {
        assertAskingPrice("매매 2억 3천 3층", 23000L);
        assertAskingPrice("매매 9천 2층", 9000L);
        assertAskingPrice("매매 3억 5백 12세대", 30500L);
        assertAskingPrice("매매 3억 2년 거주", 30000L);
        assertAskingPrice("매매 2억 3천 2룸", 23000L);
        assertAskingPrice("매매 3억 1대 주차", 30000L);
    }

    @Test
    void ignoresNumberOnNextLineAfterEok() {
        assertAskingPrice("매매 3억\n2019 준공", 30000L);
        assertAskingPrice("매매 3억\n84 전용", 30000L);
    }

    @Test
    void keepsAmountFollowedByWordStartingWithUnitLetter() {
        assertAskingPrice("매매 3억 5000 호가 조정 가능", 35000L);
    }

    @Test
    void readsDecimalBeforeCheon() {
        assertAskingPrice("매매 1.5천만", 1500L);
        assertThat(ListingTextParser.money("1.5천만")).isEqualTo(1500L);
    }

    @Test
    void readsPriceSeparatedByTabOrWideSpace() {
        assertAskingPrice("매매 2억\t3천만", 23000L);
        assertAskingPrice("매매 2억\u30003천5백만", 23500L);
        assertThat(ListingTextParser.money("3\t천만")).isEqualTo(3000L);
    }

    @Test
    void readsPlainAmountFollowedByPunctuationOrParticle() {
        assertAskingPrice("매매 2억 3,500(협의)", 23500L);
        assertAskingPrice("매매 2억 3,500/전세 2억", 23500L);
        assertAskingPrice("매매 2억 3,500.", 23500L);
        assertAskingPrice("매매 2억 3,500·남향", 23500L);
        assertAskingPrice("매매 2억 3,500~2억 5,000", 23500L);
        assertAskingPrice("매매 2억 3,500에 내놓음", 23500L);
        assertAskingPrice("매매 9,500(협의)", 9500L);
        assertAskingPrice("매매 235,000,000(협의)", 23500L);
        assertAskingPrice("매매가 23,500(만원)", 23500L);
        assertAskingPrice("매매 2억 3,500 세대분리", 23500L);
    }

    @Test
    void ignoresFloorPairAreaAndDateAfterPrice() {
        assertAskingPrice("매매 2억 3/5층", 20000L);
        assertAskingPrice("매매 3억 84/59㎡", 30000L);
        assertAskingPrice("매매 3억 2006.08.08 준공", 30000L);
        assertAskingPrice("매매 3억 862-1 봉천동", 30000L);
        assertAskingPrice("매매 3억 101동 202호", 30000L);
    }

    @Test
    void ignoresWordStartingWithCheonOrBaekAfterPrice() {
        assertAskingPrice("매매 3억 2 백화점 도보", 30000L);
        assertAskingPrice("매매 3억 1천호", 30000L);
        assertAskingPrice("매매 3억 5천세대", 30000L);
        assertAskingPrice("매매 3 억 5 천", 35000L);
    }

    @Test
    void readsAuctionPricesFollowedByRatio() {
        var d = parser.parse("2025타경 1 감정가 320,000,000(100%) 최저가 256,000,000(80%)", null);

        assertThat(d.appraisalPrice()).isEqualTo(32000L);
        assertThat(d.minimumBidPrice()).isEqualTo(25600L);
        assertThat(d.askingPrice()).isEqualTo(25600L);
    }

    @Test
    void leavesPriceEmptyWhenNoAmount() {
        assertThat(parser.parse("매매 협의", null).askingPrice()).isNull();
    }

    @Test
    void readsAppraisalAndMinimumBidInSameNotation() {
        var d = parser.parse("2025타경 1 감정가격 2.5억 최저가 1억 2천", null);

        assertThat(d.appraisalPrice()).isEqualTo(25000L);
        assertThat(d.minimumBidPrice()).isEqualTo(12000L);
        assertThat(d.askingPrice()).isEqualTo(12000L);
    }

    private void assertAskingPrice(String text, Long expected) {
        assertThat(parser.parse(text, null).askingPrice()).as(text).isEqualTo(expected);
    }
}
