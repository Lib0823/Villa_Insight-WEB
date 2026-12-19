package com.villainsight.supply;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class HousingPermitCollectorTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final String future = YearMonth.now().plusMonths(10).format(DateTimeFormatter.ofPattern("yyyyMM")) + "30";

    @Test
    void 사용승인_전_공동주택만_입주_예정으로() {
        var p = HousingPermitCollector.toProject(mapper.readTree("""
                {"platPlc":"서울특별시 관악구 봉천동 179-21번지","bldNm":"라파르낙성","purpsCdNm":"공동주택",
                 "totHhldCnt":64,"useInsptSchedDay":"%s","useInsptDay":" "}
                """.formatted(future))).orElseThrow();
        assertThat(p.households()).isEqualTo(64);
        assertThat(p.address()).isEqualTo("서울특별시 관악구 봉천동 179-21");
        assertThat(p.moveInYm()).isEqualTo(future.substring(0, 6));
    }

    @Test
    void 이미_사용승인됐거나_예정일이_없으면_뺀다() {
        assertThat(HousingPermitCollector.toProject(mapper.readTree("""
                {"purpsCdNm":"공동주택","totHhldCnt":75,"useInsptSchedDay":"20231231","useInsptDay":"20240117"}
                """))).isEmpty();
        assertThat(HousingPermitCollector.toProject(mapper.readTree("""
                {"purpsCdNm":"공동주택","totHhldCnt":75,"useInsptSchedDay":" ","useInsptDay":" "}
                """))).isEmpty();
    }
}
