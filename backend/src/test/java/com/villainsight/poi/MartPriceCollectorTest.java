package com.villainsight.poi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class MartPriceCollectorTest {

    @Test
    void 최근_달_품목별_중앙값_대비로_지수를_낸다() {
        JsonMapper mapper = JsonMapper.builder().build();
        List<JsonNode> rows = new ArrayList<>();
        StringBuilder json = new StringBuilder("[");
        String[] markets = {"A시장", "B시장", "C시장"};
        double[] factor = {1.0, 1.1, 0.9};
        for (int item = 0; item < 10; item++) {
            for (int m = 0; m < 3; m++) {
                json.append("{\"YM\":\"2026-12\",\"ITEM_CD\":\"I").append(item).append("\",\"PRC\":\"")
                        .append((int) (1000 * factor[m])).append("\",\"MRKT_MART_NM\":\"").append(markets[m])
                        .append("\",\"SGG_NM\":\"용산구\"},");
            }
        }
        json.append("{\"YM\":\"2026-11\",\"ITEM_CD\":\"I0\",\"PRC\":\"9999\",\"MRKT_MART_NM\":\"A시장\",\"SGG_NM\":\"용산구\"}]");
        mapper.readTree(json.toString()).forEach(rows::add);
        var index = MartPriceCollector.priceIndex(rows);
        assertThat(index).hasSize(3);
        assertThat(index.get(new MartPriceCollector.Market("A시장", "용산구"))).isEqualTo(100.0);
        assertThat(index.get(new MartPriceCollector.Market("B시장", "용산구"))).isEqualTo(110.0);
    }
}
