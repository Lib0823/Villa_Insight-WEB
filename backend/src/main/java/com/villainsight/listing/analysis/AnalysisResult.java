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
        BuildingMarketView buildingMarket,
        List<TradeHistory> tradeHistory,
        List<RentHistory> rentHistory,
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

    /**
     * 같은 건물 시세와 전세가율. estimatedPrice 는 같은 건물 매매 ㎡당 중위 × 이 매물 전용면적,
     * expectedJeonse 는 그 전세 ㎡당 중위 × 전용면적. 표본이 적으면 basis 가 알려 준다.
     */
    public record BuildingMarketView(Double salePpm2, int saleCount, Double jeonsePpm2, int jeonseCount,
                                     Double jeonseRatio, Double dongJeonseRatio, Long estimatedPrice,
                                     Long expectedJeonse, Double askingVsEstimate, java.time.LocalDate lastSaleDate,
                                     String comment) {
    }

    public record RentHistory(LocalDate dealDate, BigDecimal area, Integer floor, Long deposit, Long monthlyRent,
                              boolean cancelled) {
    }

    public record TradeHistory(LocalDate dealDate, BigDecimal area, Integer floor, Long price, boolean cancelled) {
    }

    public record Comparison(String label, Double ppm2, Double ratioToThis) {
    }
}
