package com.villainsight.building;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class BuildingRegisterClientTest {

    @Test
    void 여러_동을_한_건물로_요약한다() {
        String body = """
                {"response":{"body":{"items":{"item":[
                  {"mainAtchGbCdNm":"주건축물","bldNm":"삼성하우징","mainPurpsCdNm":"공동주택","useAprDay":"19980512",
                   "grndFlrCnt":4,"ugrndFlrCnt":1,"hhldCnt":8,"fmlyCnt":0,"indrAutoUtcnt":0,"oudrAutoUtcnt":5,
                   "rideUseElvtCnt":0,"platArea":"231.5"},
                  {"mainAtchGbCdNm":"부속건축물","bldNm":"","grndFlrCnt":1,"hhldCnt":0,"oudrAutoUtcnt":1,"platArea":"231.5"}
                ]},"totalCount":2}}}
                """;
        JsonNode item = JsonMapper.builder().build().readTree(body).path("response").path("body").path("items").path("item");
        List<JsonNode> items = new ArrayList<>();
        item.forEach(items::add);
        var t = BuildingRegisterClient.summarize(items).orElseThrow();
        assertThat(t.name()).isEqualTo("삼성하우징");
        assertThat(t.approvalDate()).isEqualTo(LocalDate.of(1998, 5, 12));
        assertThat(t.groundFloors()).isEqualTo(4);
        assertThat(t.households()).isEqualTo(8);
        assertThat(t.parkingSpaces()).isEqualTo(5);
        assertThat(t.siteArea()).isEqualTo(231.5);
    }
}
