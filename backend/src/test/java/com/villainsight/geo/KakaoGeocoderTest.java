package com.villainsight.geo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class KakaoGeocoderTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void 첫_결과의_좌표와_행정동_코드를_읽는다() {
        var p = KakaoGeocoder.parse(mapper, """
                {"meta":{"total_count":1},"documents":[{"address_name":"서울 관악구 봉천동 1570-1",
                 "x":"126.951","y":"37.482","address":{"b_code":"1162010100","h_code":"1162058500"}}]}
                """).orElseThrow();
        assertThat(p.lng()).isEqualTo(126.951);
        assertThat(p.lat()).isEqualTo(37.482);
        assertThat(p.hCode()).isEqualTo("1162058500");
    }

    @Test
    void 결과가_없으면_빈_값() {
        assertThat(KakaoGeocoder.parse(mapper, "{\"meta\":{\"total_count\":0},\"documents\":[]}")).isEmpty();
    }

    @Test
    void 도로명_검색_결과를_지번_필지로_바꾼다() {
        String body = """
                {"documents":[{"x":"126.95","y":"37.47","address":{"address_name":"서울 관악구 봉천동 281-66",
                "b_code":"1162010100","h_code":"1162058500","main_address_no":"281","sub_address_no":"66",
                "mountain_yn":"N","region_3depth_name":"봉천동"},
                "road_address":{"address_name":"서울 관악구 남부순환로 1","building_name":"삼성하우징"}}]}
                """;
        var p = KakaoGeocoder.parseParcel(JsonMapper.builder().build(), body).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(p.sggCd()).isEqualTo("11620");
        org.assertj.core.api.Assertions.assertThat(p.umdNm()).isEqualTo("봉천동");
        org.assertj.core.api.Assertions.assertThat(p.jibun()).isEqualTo("281-66");
        org.assertj.core.api.Assertions.assertThat(p.buildingName()).isEqualTo("삼성하우징");
    }
}
