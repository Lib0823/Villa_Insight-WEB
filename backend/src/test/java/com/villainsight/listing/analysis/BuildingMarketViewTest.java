package com.villainsight.listing.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import com.villainsight.listing.analysis.AnalysisInputs.BuildingMarket;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BuildingMarketViewTest {

    private AnalysisInputs inputs(BuildingMarket m) {
        return AnalysisInputs.builder().askingPrice(30_000).area(50).buildingMarket(m).dongJeonseRatio(0.6).build();
    }

    @Test
    void 같은_건물_시세로_추정가와_전세가율을_낸다() {
        var m = new BuildingMarket(500.0, 4, 420.0, 3, null, 0, LocalDate.of(2026, 5, 1));
        var in = inputs(m);
        var v = VillaAnalysisService.buildingMarket(in);
        assertThat(v.estimatedPrice()).isEqualTo(25_000L);
        assertThat(v.expectedJeonse()).isEqualTo(21_000L);
        assertThat(v.askingVsEstimate()).isEqualTo(1.2);
        assertThat(v.jeonseRatio()).isEqualTo(0.84);
        assertThat(v.comment()).contains("20% 높습니다").contains("깡통전세");
        assertThat(in.jeonseRatioFromBuilding()).isTrue();
        assertThat(in.effectiveJeonseRatio()).isEqualTo(0.84);
    }

    @Test
    void 표본이_적으면_동_전세가율을_쓴다() {
        var in = inputs(new BuildingMarket(500.0, 1, 420.0, 1, null, 0, null));
        assertThat(in.jeonseRatioFromBuilding()).isFalse();
        assertThat(in.effectiveJeonseRatio()).isEqualTo(0.6);
        assertThat(VillaAnalysisService.buildingMarket(in).comment()).contains("1건뿐");
    }
}
