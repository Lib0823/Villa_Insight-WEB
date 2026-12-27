package com.villainsight.listing.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.villainsight.listing.analysis.AnalysisInputs;
import com.villainsight.listing.analysis.LiquidityScore;
import com.villainsight.listing.analysis.RiskCheck.Status;
import com.villainsight.listing.analysis.RiskChecker;
import com.villainsight.trade.infra.PublicDataApiException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class OnbidListingAdapterTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 12, 20, 12, 0, 0, 0, ZoneOffset.ofHours(9));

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
        assertThat(d.title()).isEqualTo("[공매] 서울특별시 강북구 번동 123 하늘빌라 302호 · 물건번호 2026-01234-001");
        assertThat(d.floor()).isEqualTo(3);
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
    void 마감_전_가장_이른_회차를_고른다() {
        var page = OnbidListingAdapter.parse(mapper, """
                {"body":{"items":{"item":[
                  {"cltrMngNo":"C","cltrUsgSclsCtgrNm":"다세대주택","pbctStatCd":"0003","cltrBidEndDt":"202612011600","lowstBidPrcIndctCont":"300000000"},
                  {"cltrMngNo":"C","cltrUsgSclsCtgrNm":"다세대주택","pbctStatCd":"0001","cltrBidEndDt":"202701201600","lowstBidPrcIndctCont":"240000000"},
                  {"cltrMngNo":"C","cltrUsgSclsCtgrNm":"다세대주택","pbctStatCd":"0001","cltrBidEndDt":"202701061600","lowstBidPrcIndctCont":"270000000"},
                  {"cltrMngNo":"C","cltrUsgSclsCtgrNm":"다세대주택","pbctStatCd":"0001","cltrBidEndDt":"299901021600"}]}}}
                """);
        var d = OnbidListingAdapter.pick(page.items(), NOW);
        assertThat(d.askingPrice()).isEqualTo(27000L);
        assertThat(d.closesAt().getDayOfMonth()).isEqualTo(6);
        assertThat(OnbidListingAdapter.parseBidTime("299901021600")).isNull();
    }

    @Test
    void 지난_회차만_남았으면_수의계약일_때만_살_수_있다() {
        var page = OnbidListingAdapter.parse(mapper, """
                {"body":{"items":{"item":[
                  {"cltrMngNo":"D","cltrUsgSclsCtgrNm":"도시형생활주택","onbidCltrNm":"수유동 201호","pbctStatCd":"0009","cltrBidEndDt":"202608311300","lowstBidPrcIndctCont":"297000000"},
                  {"cltrMngNo":"E","cltrUsgSclsCtgrNm":"다세대주택","pbctStatCd":"0003","cltrBidEndDt":"202608311300"}]}}}
                """);
        var d = OnbidListingAdapter.pick(List.of(page.items().get(0)), NOW);
        assertThat(d.title()).startsWith("[공매·수의계약] 수유동 201호");
        assertThat(d.closesAt()).isNull();
        assertThat(d.askingPrice()).isEqualTo(29700L);
        assertThat(OnbidListingAdapter.pick(List.of(page.items().get(1)), NOW)).isNull();
    }

    @Test
    void 물건명에서_층을_읽는다() {
        assertThat(OnbidListingAdapter.floorOf("서울 강북구 번동 123 하늘빌라 302호")).isEqualTo(3);
        assertThat(OnbidListingAdapter.floorOf("호안빌 1201호 다세대주택")).isEqualTo(12);
        assertThat(OnbidListingAdapter.floorOf("가나빌라 B01호")).isEqualTo(-1);
        assertThat(OnbidListingAdapter.floorOf("가나빌라 지하층 1호")).isEqualTo(-1);
        assertThat(OnbidListingAdapter.floorOf("봉천동 1689-8 외 1필지 제2층 제301호")).isEqualTo(2);
        assertThat(OnbidListingAdapter.floorOf("가나빌라")).isNull();
    }

    @Test
    void 물건명의_지하_표기는_음수_층으로_읽는다() {
        assertThat(OnbidListingAdapter.floorOf("가나빌라 지하1층 102호")).isEqualTo(-1);
        assertThat(OnbidListingAdapter.floorOf("가나빌라 지하 제102호")).isEqualTo(-1);
        assertThat(OnbidListingAdapter.floorOf("가나빌라 B001호")).isEqualTo(-1);
        assertThat(OnbidListingAdapter.floorOf("가나빌라 B201호")).isEqualTo(-2);
        assertThat(OnbidListingAdapter.floorOf("가나빌라 지하2층 201호")).isEqualTo(-2);
        assertThat(OnbidListingAdapter.floorOf("가나빌라 지하")).isEqualTo(-1);
    }

    @Test
    void 온비드_지하층_매물은_반지하_침수_점검에서_주의다() {
        for (String name : List.of("가나빌라 B01호", "가나빌라 지하층 1호")) {
            var in = AnalysisInputs.builder().askingPrice(10_000).area(40)
                    .floor(OnbidListingAdapter.floorOf(name)).manualChecks(Map.of()).build();
            var check = new RiskChecker().check(in, new LiquidityScore(10, List.of())).stream()
                    .filter(c -> c.code().equals("BASEMENT_FLOOD")).findFirst().orElseThrow();
            assertThat(check.status()).as(name).isEqualTo(Status.CAUTION);
            assertThat(check.detail()).as(name).isEqualTo("반지하(지하층) 세대");
        }
    }

    @Test
    void 오피스텔은_이름에_다세대가_있어도_뺀다() {
        var page = OnbidListingAdapter.parse(mapper, """
                {"body":{"items":{"item":{"cltrMngNo":"F","cltrUsgSclsCtgrNm":"오피스텔","onbidCltrNm":"다세대 오피스텔 101호","pbctStatCd":"0001"}}}}
                """);
        assertThat(OnbidListingAdapter.toDraft(page.items().getFirst())).isNull();
    }

    @Test
    void PNU_에서_시군구와_지번을_꺼낸다() {
        assertThat(OnbidListingAdapter.pnuSgg("1141011600000720022")).isEqualTo("11410");
        assertThat(OnbidListingAdapter.pnuJibun("1141011600000720022")).isEqualTo("72-22");
        assertThat(OnbidListingAdapter.pnuJibun("1141011600200150000")).isEqualTo("산 15");
        assertThat(OnbidListingAdapter.pnuJibun("bad")).isNull();
    }
}
