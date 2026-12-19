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
}
