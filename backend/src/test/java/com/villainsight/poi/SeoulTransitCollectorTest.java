package com.villainsight.poi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class SeoulTransitCollectorTest {

    @Test
    void 정류장마다_서로_다른_노선을_센다() {
        JsonMapper mapper = JsonMapper.builder().build();
        List<JsonNode> rows = new ArrayList<>();
        mapper.readTree("""
                [{"STOPS_ID":"100000003","RTE_ID":"A"},{"STOPS_ID":"100000003","RTE_ID":"B"},
                 {"STOPS_ID":"100000003","RTE_ID":"A"},{"STOPS_ID":"101000057","RTE_ID":"A"},{"STOPS_ID":"","RTE_ID":"C"}]
                """).forEach(rows::add);
        var counts = SeoulTransitCollector.countRoutes(rows);
        assertThat(counts).containsEntry("100000003", 2).containsEntry("101000057", 1).hasSize(2);
    }
}
