package com.villainsight.listing.analysis;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.Builder;

/**
 * 매물 분석에 필요한 사실들을 한곳에 모은 값. 로더가 채우고, 판정 로직은 이것만 본다(테스트 용이).
 * 금액은 만 원, 면적은 ㎡.
 */
@Builder(toBuilder = true)
public record AnalysisInputs(
        long askingPrice,
        double area,
        Integer floor,
        Integer buildYear,
        // 건축물대장 (없으면 null)
        BuildingFacts building,
        // 공시가 (원 단위가 아닌 만 원). estimated=true 면 동 중위 배수로 추정
        Long officialPrice,
        boolean officialPriceEstimated,
        // 주변·동 시세
        Double nearbyMedianPpm2,
        int nearbyTradeCount,
        // 같은 건물(지번) 실거래. 없으면 null
        BuildingMarket buildingMarket,
        Double dongMedianPpm2,
        Double dongOldBuildingPpm2,
        Double dongJeonseRatio,
        Double dongMonthlyRentPpm2,
        Double dongJeonseDepositPpm2,
        Double dongAptPpm2,
        Double dongOfficetelPpm2,
        Double dongAnnualGrowth,
        Double regionTotalScore,
        // 정비구역 (없으면 null)
        ZoneFacts zone,
        boolean adjustedArea,
        String sggName,
        // 사람이 확인한 결과 {"VIOLATION":"PASS"...}
        Map<String, String> manualChecks) {

    public record BuildingFacts(String name, String mainUse, LocalDate approvalDate, int groundFloors,
                                int undergroundFloors, int households, int parkingSpaces, int elevators,
                                double siteArea, double totalUnitArea, double slopePercent, boolean floodHistory) {
    }

    /**
     * 같은 지번 건물의 실거래 요약. 매매는 최근 3년, 전세는 최근 2년(월세 0).
     * jeonseRatio 는 전세 ㎡당 중위 / 매매 ㎡당 중위.
     */
    public record BuildingMarket(Double salePpm2, int saleCount, Double jeonsePpm2, int jeonseCount,
                                 Double monthlyRentPpm2, int monthlyCount, java.time.LocalDate lastSaleDate) {

        public Double jeonseRatio() {
            return salePpm2 == null || jeonsePpm2 == null || salePpm2 == 0 ? null : jeonsePpm2 / salePpm2;
        }
    }

    /** 전세가율: 같은 건물 매매·전세가 각 2건 이상이면 건물 값, 아니면 동 값. */
    public Double effectiveJeonseRatio() {
        return jeonseRatioFromBuilding() ? buildingMarket.jeonseRatio() : dongJeonseRatio;
    }

    public boolean jeonseRatioFromBuilding() {
        return buildingMarket != null && buildingMarket.saleCount() >= 2 && buildingMarket.jeonseCount() >= 2
                && buildingMarket.jeonseRatio() != null;
    }

    public record ZoneFacts(String name, String zoneType, String stage, LocalDate rightsBaseDate) {

        public boolean afterUnionEstablished() {
            return List.of("조합설립인가", "사업시행인가", "관리처분인가").contains(stage);
        }
    }

    public double askingPpm2() {
        return askingPrice / area;
    }

    public Double officialRatio() {
        return officialPrice == null || officialPrice == 0 ? null : askingPrice / (double) officialPrice;
    }
}
