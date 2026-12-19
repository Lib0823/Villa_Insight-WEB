package com.villainsight.listing.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.villainsight.trade.infra.PublicDataApiException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class OnbidListingAdapterTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    private static final String PAGE = """
            {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
             "body":{"totalCount":"2","numOfRows":"100","pageNo":"1","items":{"item":[
              {"cltrMngNo":"2026-01234-001","pbctCdtnNo":7,"onbidCltrNm":"서울특별시 강북구 번동 123 하늘빌라 302호",
               "cltrUsgLclsCtgrNm":"부동산","cltrUsgMclsCtgrNm":"주거용건물","cltrUsgSclsCtgrNm":"다세대주택",
               "lctnSdnm":"서울특별시","lctnSggnm":"강북구","lctnEmdNm":"번동","bldSqms":41.5,
               "lowstBidPrcIndctCont":"123,450,000","apslEvlAmt":176000000,"cltrBidEndDt":"202612241700",
               "pbctStatCd":"0002","alcYn":"N"},
              {"cltrMngNo":"2026-09999-001","pbctCdtnNo":1,"onbidCltrNm":"서울특별시 중구 상가",
               "cltrUsgSclsCtgrNm":"근린생활시설","pbctStatCd":"0002"}
             ]}}}}
            """;

    @Test
    void 다세대만_남기고_필드를_매핑한다() {
        var page = OnbidListingAdapter.parse(mapper, PAGE);
        assertThat(page.totalCount()).isEqualTo(2);
        var drafts = page.items().stream().map(OnbidListingAdapter::toDraft).filter(d -> d != null).toList();
        assertThat(drafts).hasSize(1);
        var d = drafts.getFirst();
        assertThat(d.externalId()).isEqualTo("2026-01234-001");
        assertThat(d.title()).isEqualTo("[공매] 서울특별시 강북구 번동 123 하늘빌라 302호");
        assertThat(d.address()).isEqualTo("서울특별시 강북구 번동");
        assertThat(d.umdNm()).isEqualTo("번동");
        assertThat(d.exclusiveArea()).isEqualByComparingTo(new BigDecimal("41.5"));
        assertThat(d.askingPrice()).isEqualTo(12345L);
        assertThat(d.closesAt()).isNotNull();
        assertThat(d.closesAt().getHour()).isEqualTo(17);
    }

    @Test
    void 한_건이면_item_이_객체로_온다() {
        String one = """
                {"header":{"resultCode":"00"},"body":{"totalCount":1,"items":{"item":
                 {"cltrMngNo":"A","pbctCdtnNo":1,"onbidCltrNm":"연립주택","lowstBidPrcIndctCont":"비공개",
                  "apslEvlAmt":250000000,"alcYn":"Y"}}}}
                """;
        var page = OnbidListingAdapter.parse(mapper, one);
        var d = OnbidListingAdapter.toDraft(page.items().getFirst());
        assertThat(d.title()).startsWith("[공매][지분]");
        assertThat(d.askingPrice()).isEqualTo(25000L);
    }

    @Test
    void 결과코드가_정상이_아니면_예외() {
        String err = """
                {"response":{"header":{"resultCode":"30","resultMsg":"SERVICE KEY IS NOT REGISTERED ERROR."}}}
                """;
        assertThatThrownBy(() -> OnbidListingAdapter.parse(mapper, err))
                .isInstanceOf(PublicDataApiException.class).hasMessageContaining("30");
    }

    @Test
    void 취소된_물건은_뺀다() {
        String cancelled = """
                {"body":{"items":{"item":{"cltrMngNo":"B","onbidCltrNm":"다세대","pbctStatCd":"0012"}}}}
                """;
        var page = OnbidListingAdapter.parse(mapper, cancelled);
        assertThat(OnbidListingAdapter.toDraft(page.items().getFirst())).isNull();
    }

    @Test
    void 진행중_회차를_먼저_고르고_미정_일정은_비운다() {
        var page = OnbidListingAdapter.parse(mapper, """
                {"body":{"items":{"item":[
                  {"cltrMngNo":"C","pbctStatCd":"0001","cltrBidEndDt":"202612301600"},
                  {"cltrMngNo":"C","pbctStatCd":"0002","cltrBidEndDt":"202612311600"},
                  {"cltrMngNo":"C","pbctStatCd":"0001","cltrBidEndDt":"299901021600"}]}}}
                """);
        var items = page.items();
        assertThat(OnbidListingAdapter.rank(items.get(1))).isLessThan(OnbidListingAdapter.rank(items.get(0)));
        assertThat(OnbidListingAdapter.rank(items.get(0))).isLessThan(OnbidListingAdapter.rank(items.get(2)));
        assertThat(OnbidListingAdapter.parseBidTime("299901021600")).isNull();
    }

    @Test
    void PNU_에서_시군구와_지번을_꺼낸다() {
        assertThat(OnbidListingAdapter.pnuSgg("1141011600000720022")).isEqualTo("11410");
        assertThat(OnbidListingAdapter.pnuJibun("1141011600000720022")).isEqualTo("72-22");
        assertThat(OnbidListingAdapter.pnuJibun("1141011600200150000")).isEqualTo("산 15");
        assertThat(OnbidListingAdapter.pnuJibun("bad")).isNull();
    }
}
