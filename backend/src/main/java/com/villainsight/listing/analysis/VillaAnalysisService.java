package com.villainsight.listing.analysis;

import com.villainsight.common.config.AppProperties;
import com.villainsight.listing.analysis.AnalysisResult.BuildingInfo;
import com.villainsight.listing.analysis.AnalysisResult.Comparison;
import com.villainsight.listing.analysis.AnalysisResult.PriceGauge;
import com.villainsight.listing.analysis.AnalysisResult.BuildingMarketView;
import com.villainsight.listing.analysis.AnalysisResult.RentHistory;
import com.villainsight.listing.analysis.AnalysisResult.TradeHistory;
import com.villainsight.listing.application.ListingService;
import com.villainsight.listing.domain.Listing;
import com.villainsight.rule.application.ProfileService;
import com.villainsight.trade.domain.RealTradeRepository;
import com.villainsight.trade.domain.TradeKind;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 매물 분석: 입력 모으기 → 리스크 체크 → 빌라 점수 → 판정 → 6년 시뮬레이션. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VillaAnalysisService {

    static final double FAIR_LOW = 1.2;
    static final double FAIR_HIGH = 1.45;

    private final ListingService listingService;
    private final AnalysisInputLoader loader;
    private final RiskChecker riskChecker;
    private final VillaScorer scorer;
    private final VerdictJudge judge;
    private final HoldingSimulator simulator;
    private final ProfileService profileService;
    private final RealTradeRepository tradeRepository;
    private final AppProperties properties;

    public AnalysisResult analyze(Long listingId, SimulationRequest request) {
        Listing listing = listingService.get(listingId);
        SimulationRequest req = request == null ? SimulationRequest.defaults() : request;
        AnalysisInputs in = loader.load(listing, null);
        LiquidityScore liquidity = scorer.liquidity(in);
        List<RiskCheck> risks = riskChecker.check(in, liquidity);
        VillaScore score = scorer.score(in, risks, liquidity);
        Verdict verdict = judge.judge(in, risks, score);
        Simulation simulation = simulator.simulate(in, profileService.current(), req,
                properties.analysis().rentConversionRate());
        return new AnalysisResult(listingService.item(listingId), verdict, verdict.decision().label(), gauge(in),
                score, risks, in.manualChecks(), liquidity, buildingInfo(in), buildingMarket(in), history(listing),
                rentHistory(listing), comparisons(in), simulation,
                fieldChecklist(in), listingService.externalLinks(listing.getAddress()), listing.getMemo());
    }

    /** 비교용 요약(내 관심 나란히 비교). */
    public AnalysisSummary summarize(Long listingId) {
        Listing listing = listingService.get(listingId);
        AnalysisInputs in = loader.load(listing, null);
        LiquidityScore liquidity = scorer.liquidity(in);
        List<RiskCheck> risks = riskChecker.check(in, liquidity);
        VillaScore score = scorer.score(in, risks, liquidity);
        Verdict verdict = judge.judge(in, risks, score);
        Simulation sim = simulator.simulate(in, profileService.current(), SimulationRequest.defaults(),
                properties.analysis().rentConversionRate());
        return new AnalysisSummary(listingId, listing.getTitle(), listing.getAskingPrice(), in.area(), in.officialRatio(),
                score.total(), verdict.decision().label(), liquidity.points(),
                risks.stream().filter(r -> r.status() != RiskCheck.Status.PASS).count(), sim.cashNeeded(),
                sim.rentalYieldPercent(), sim.totalReturnPercent());
    }

    public record AnalysisSummary(Long listingId, String title, Long askingPrice, double area, Double officialRatio,
                                  double villaScore, String verdict, double liquidity, long openRisks, long cashNeeded,
                                  double rentalYield, double totalReturn) {
    }

    private PriceGauge gauge(AnalysisInputs in) {
        Double ratio = in.officialRatio();
        String comment;
        if (ratio == null) {
            comment = "공시가 정보가 없어 배수를 계산하지 못했습니다";
        } else if (ratio <= 1.2) {
            comment = "공시가에 가까운 가격입니다";
        } else if (ratio <= 1.45) {
            comment = "시세 수준입니다 (현실화율 69% 기준 시세 ≈ 공시가 1.45배)";
        } else if (ratio < 2.0) {
            comment = "시세보다 비쌉니다. 가격 협상이 필요합니다";
        } else {
            comment = "공시가 2배 이상, 보류 기준입니다";
        }
        Long official = in.officialPrice();
        return new PriceGauge(official, in.officialPriceEstimated(), ratio,
                official == null ? null : Math.round(official * FAIR_LOW),
                official == null ? null : Math.round(official * FAIR_HIGH), in.nearbyMedianPpm2(), in.askingPpm2(),
                comment);
    }

    private BuildingInfo buildingInfo(AnalysisInputs in) {
        var b = in.building();
        if (b == null) {
            return null;
        }
        Double share = b.totalUnitArea() > 0 ? b.siteArea() * in.area() / b.totalUnitArea() : null;
        return new BuildingInfo(b.name(), b.mainUse(), b.approvalDate(), b.groundFloors(), b.undergroundFloors(),
                b.households(), b.parkingSpaces(), b.elevators(), b.siteArea(),
                share == null ? null : Math.round(share * 10) / 10.0);
    }

    static BuildingMarketView buildingMarket(AnalysisInputs in) {
        var m = in.buildingMarket();
        if (m == null) {
            return null;
        }
        Long estimate = m.salePpm2() == null ? null : Math.round(m.salePpm2() * in.area());
        Long jeonse = m.jeonsePpm2() == null ? null : Math.round(m.jeonsePpm2() * in.area());
        Double vs = estimate == null || estimate == 0 ? null : Math.round(in.askingPrice() * 100.0 / estimate) / 100.0;
        Double ratio = m.jeonseRatio() == null ? null : Math.round(m.jeonseRatio() * 1000) / 1000.0;
        List<String> notes = new ArrayList<>();
        if (m.saleCount() == 0) {
            notes.add("최근 3년 같은 건물 매매가 없어 동·반경 시세로 판단하세요");
        } else if (m.saleCount() < 3) {
            notes.add("같은 건물 매매가 " + m.saleCount() + "건뿐이라 참고만 하세요");
        }
        if (vs != null) {
            notes.add(vs > 1.1 ? String.format("호가가 같은 건물 시세보다 %.0f%% 높습니다", (vs - 1) * 100)
                    : vs < 0.9 ? String.format("호가가 같은 건물 시세보다 %.0f%% 낮습니다", (1 - vs) * 100)
                    : "호가가 같은 건물 시세 수준입니다");
        }
        if (ratio != null && m.jeonseCount() >= 2) {
            notes.add(ratio >= 0.8 ? "전세가율 80% 이상, 깡통전세 위험 구간입니다"
                    : ratio >= 0.7 ? "전세가율 70%대, 갭은 작지만 역전세에 주의하세요"
                    : "전세가율 70% 미만입니다");
        }
        return new BuildingMarketView(m.salePpm2(), m.saleCount(), m.jeonsePpm2(), m.jeonseCount(), ratio,
                in.dongJeonseRatio() == null ? null : Math.round(in.dongJeonseRatio() * 1000) / 1000.0, estimate,
                jeonse, vs, m.lastSaleDate(), String.join(". ", notes));
    }

    private List<RentHistory> rentHistory(Listing l) {
        if (l.getJibun() == null) {
            return List.of();
        }
        return tradeRepository.findByAddress(l.getSggCd(), l.getUmdNm(), l.getJibun(), TradeKind.VILLA_RENT).stream()
                .limit(30)
                .map(t -> new RentHistory(t.getDealDate(), t.getExclusiveArea(), t.getFloor(), t.getDeposit(),
                        t.getMonthlyRent(), t.isCancelled()))
                .toList();
    }

    private List<TradeHistory> history(Listing l) {
        if (l.getJibun() == null) {
            return List.of();
        }
        return tradeRepository.findByAddress(l.getSggCd(), l.getUmdNm(), l.getJibun(), TradeKind.VILLA_SALE).stream()
                .limit(30)
                .map(t -> new TradeHistory(t.getDealDate(), t.getExclusiveArea(), t.getFloor(), t.getPrice(),
                        t.isCancelled()))
                .toList();
    }

    private List<Comparison> comparisons(AnalysisInputs in) {
        double own = in.askingPpm2();
        List<Comparison> list = new ArrayList<>();
        list.add(new Comparison("이 매물", own, 1.0));
        if (in.buildingMarket() != null) {
            add(list, "같은 건물 매매 중위(3년)", in.buildingMarket().salePpm2(), own);
        }
        add(list, "같은 동 빌라 중위", in.dongMedianPpm2(), own);
        add(list, "반경 300m 빌라 중위", in.nearbyMedianPpm2(), own);
        add(list, "같은 동 아파트 중위", in.dongAptPpm2(), own);
        add(list, "같은 동 오피스텔 중위", in.dongOfficetelPpm2(), own);
        return list;
    }

    private static void add(List<Comparison> list, String label, Double ppm2, double own) {
        if (ppm2 != null) {
            list.add(new Comparison(label, ppm2, ppm2 / own));
        }
    }

    private static List<String> fieldChecklist(AnalysisInputs in) {
        List<String> list = new ArrayList<>(List.of(
                "역·정류장까지 실제로 걸어 보고 시간과 경사 확인",
                "주차 대수와 실제 주차 가능 여부(기계식·이중주차)",
                "외벽 균열, 누수 흔적, 옥상 방수 상태",
                "결로·곰팡이(북향·저층·반지하)",
                "주변 소음·악취, 밤 시간 분위기",
                "근처 공인중개사 2곳 이상에 시세·임대 수요 확인",
                "건축물대장 위반건축물 표시와 등기부 권리관계 열람"));
        if (in.zone() != null) {
            list.add("정비구역 단계와 조합 동향을 구청·조합에 확인");
        }
        if (in.floor() != null && in.floor() < 0) {
            list.add("반지하 채광·환기·침수 대비(역류 방지 시설)");
        }
        return list;
    }
}
