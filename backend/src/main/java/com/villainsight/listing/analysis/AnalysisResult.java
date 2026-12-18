package com.villainsight.listing.analysis;

import com.villainsight.listing.api.dto.ListingDtos.ExternalLink;
import com.villainsight.listing.api.dto.ListingDtos.ListingItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 매물 분석 화면 한 장. 결론(판정)이 맨 위. */
public record AnalysisResult(
        ListingItem listing,
        Verdict verdict,
        String verdictLabel,
        PriceGauge priceGauge,
        VillaScore villaScore,
        List<RiskCheck> riskChecks,
        java.util.Map<String, String> manualChecks,
        LiquidityScore liquidity,
        BuildingInfo building,
        List<TradeHistory> tradeHistory,
        List<Comparison> comparisons,
        Simulation simulation,
        List<String> fieldChecklist,
        List<ExternalLink> externalLinks,
        String memo) {

    /** 공시가 배수 게이지: 1.0(로또) ~ 2.0(호구). 적정 매수가는 공시가 1.2~1.45배. */
    public record PriceGauge(Long officialPrice, boolean estimated, Double ratio, Long fairPriceLow,
                             Long fairPriceHigh, Double nearbyMedianPpm2, Double askingPpm2, String comment) {
    }

    public record BuildingInfo(String name, String mainUse, LocalDate approvalDate, Integer groundFloors,
                               Integer undergroundFloors, Integer households, Integer parkingSpaces, Integer elevators,
                               Double siteArea, Double estimatedLandShare) {
    }

    public record TradeHistory(LocalDate dealDate, BigDecimal area, Integer floor, Long price, boolean cancelled) {
    }

    public record Comparison(String label, Double ppm2, Double ratioToThis) {
    }
}
