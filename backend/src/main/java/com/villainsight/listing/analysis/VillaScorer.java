package com.villainsight.listing.analysis;

import com.villainsight.common.util.Stats;
import com.villainsight.listing.analysis.AnalysisInputs.BuildingFacts;
import com.villainsight.listing.analysis.LiquidityScore.Part;
import com.villainsight.listing.analysis.RiskCheck.Status;
import com.villainsight.listing.analysis.VillaScore.Component;
import java.util.ArrayList;
import java.util.List;

/** 설계안의 빌라 점수 배점을 그대로 옮긴 계산기. */
@org.springframework.stereotype.Component
public class VillaScorer {

    public LiquidityScore liquidity(AnalysisInputs in) {
        List<Part> parts = new ArrayList<>();
        double trades = Math.min(6, in.nearbyTradeCount() / 2.0);
        parts.add(new Part("거래량", trades, 6, "반경 300m 같은 유형 연간 " + in.nearbyTradeCount() + "건"));
        BuildingFacts b = in.building();
        if (b != null && b.households() > 0) {
            double perHousehold = b.parkingSpaces() / (double) b.households();
            parts.add(new Part("주차", Math.min(5, perHousehold / 0.7 * 5), 5, String.format("세대당 %.2f대", perHousehold)));
        } else {
            parts.add(new Part("주차", 2, 5, "정보 없음"));
        }
        boolean goodSize = in.area() >= 40 && in.area() <= 60;
        double sizePoints = goodSize ? 4 : (in.area() >= 30 && in.area() <= 75 ? 2 : 0);
        parts.add(new Part("평수", sizePoints, 4, String.format("전용 %.1f㎡ (40~60㎡ 선호)", in.area())));
        double floorPoints;
        String floorDetail;
        if (in.floor() == null) {
            floorPoints = 1.5;
            floorDetail = "층 정보 없음";
        } else if (in.floor() < 0) {
            floorPoints = 0;
            floorDetail = "반지하";
        } else if (in.floor() <= 3 || (b != null && b.elevators() > 0)) {
            floorPoints = 3;
            floorDetail = in.floor() + "층" + (b != null && b.elevators() > 0 ? ", 승강기 있음" : "");
        } else {
            floorPoints = 1;
            floorDetail = in.floor() + "층, 승강기 없음";
        }
        parts.add(new Part("층·승강기", floorPoints, 3, floorDetail));
        if (b != null) {
            double slope = b.slopePercent();
            parts.add(new Part("경사", slope < 5 ? 2 : slope < 10 ? 1 : 0, 2, String.format("역까지 경사 %.1f%%", slope)));
        } else {
            parts.add(new Part("경사", 1, 2, "정보 없음"));
        }
        double total = parts.stream().mapToDouble(Part::points).sum();
        return new LiquidityScore(Stats.round1(total), parts);
    }

    public VillaScore score(AnalysisInputs in, List<RiskCheck> risks, LiquidityScore liquidity) {
        List<Component> components = new ArrayList<>();
        components.add(price(in));
        components.add(risk(risks));
        components.add(new Component("LIQUIDITY", "팔기 쉬운 정도", liquidity.points(), 20, liquidity.summary()));
        components.add(income(in));
        double location = in.regionTotalScore() == null ? 7.5 : Stats.clamp(in.regionTotalScore() / 1100 * 15, 0, 15);
        components.add(new Component("LOCATION", "입지", Stats.round1(location), 15,
                in.regionTotalScore() == null ? "동 점수 없음(중간값)" : String.format("동 점수 %.0f / 1100", in.regionTotalScore())));
        double total = components.stream().mapToDouble(Component::points).sum();
        return new VillaScore(Stats.round1(total), components);
    }

    private Component price(AnalysisInputs in) {
        Double ratio = in.officialRatio();
        double ratioPoints = ratio == null ? 10 : Stats.clamp((2.0 - ratio) / 1.0 * 20, 0, 20);
        double nearbyPoints = 2.5;
        String nearbyDetail = "주변 시세 없음";
        if (in.nearbyMedianPpm2() != null) {
            double rel = in.askingPpm2() / in.nearbyMedianPpm2();
            nearbyPoints = Stats.clamp((1.3 - rel) / 0.3 * 5, 0, 5);
            nearbyDetail = String.format("주변 300m ㎡당 중위가 대비 %.0f%%", rel * 100);
        }
        String detail = (ratio == null ? "공시가 없음" : String.format("공시가 %.2f배", ratio)) + ", " + nearbyDetail;
        return new Component("PRICE", "가격", Stats.round1(ratioPoints + nearbyPoints), 25, detail);
    }

    private Component risk(List<RiskCheck> risks) {
        long checks = risks.stream().filter(r -> r.status() == Status.CHECK).count();
        long cautions = risks.stream().filter(r -> r.status() == Status.CAUTION || r.status() == Status.BLOCK).count();
        double points = Stats.clamp(25 - checks * 3 - cautions * 5, 0, 25);
        return new Component("RISK", "리스크", points, 25, "확인 필요 " + checks + "건(−3), 주의·보류 " + cautions + "건(−5)");
    }

    private Component income(AnalysisInputs in) {
        double points = 0;
        List<String> details = new ArrayList<>();
        if (in.dongJeonseRatio() != null) {
            double jr = in.dongJeonseRatio();
            double p = jr > 0.8 ? 0 : Stats.clamp((0.8 - jr) / 0.1 * 5, 0, 5);
            points += p;
            details.add(String.format("전세가율 %.0f%%", jr * 100));
        } else {
            points += 2.5;
        }
        if (in.dongMonthlyRentPpm2() != null) {
            double yield = in.dongMonthlyRentPpm2() * 12 / in.askingPpm2() * 100;
            points += Stats.clamp((yield - 3) / 2 * 6, 0, 6);
            details.add(String.format("예상 월세수익률 %.1f%%", yield));
        } else {
            points += 3;
        }
        if (in.officialPrice() != null) {
            double headroom = in.officialPrice() * RiskChecker.JEONSE_GUARANTEE_MULTIPLIER / in.askingPrice();
            points += headroom >= 0.8 ? 4 : headroom >= 0.6 ? 2 : 0;
            details.add(String.format("126%% 한도 = 매수가의 %.0f%%", headroom * 100));
        } else {
            points += 2;
        }
        return new Component("INCOME", "수익", Stats.round1(points), 15, String.join(", ", details));
    }
}
