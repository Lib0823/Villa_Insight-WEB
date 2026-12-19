package com.villainsight.listing.analysis;

import com.villainsight.listing.analysis.AnalysisInputs.BuildingFacts;
import com.villainsight.listing.analysis.RiskCheck.Mode;
import com.villainsight.listing.analysis.RiskCheck.Status;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 리스크 체크 10개. 자동으로 판단할 수 있는 것과 사람이 확인해야 하는 것을 나눈다.
 * 수동 항목은 manualChecks 에 사람이 넣은 값(PASS/CAUTION/BLOCK)을 그대로 쓰고, 없으면 '확인 필요'.
 */
@Component
public class RiskChecker {

    static final double JEONSE_GUARANTEE_MULTIPLIER = 1.26;
    static final int OLD_BUILDING_YEARS = 28;
    static final int NEW_BUILDING_YEARS = 5;

    public List<RiskCheck> check(AnalysisInputs in, LiquidityScore liquidity) {
        List<RiskCheck> checks = new ArrayList<>();
        checks.add(manual(in, "VIOLATION", "위반건축물 표시", "전세보증·대출 거절, 이행강제금", "세움터·정부24 건축물대장 열람"));
        checks.add(neighborhoodUse(in));
        checks.add(basementFlood(in));
        checks.add(redevelopmentStage(in));
        checks.add(rightsBaseDate(in));
        checks.add(jeonseGuarantee(in));
        checks.add(manual(in, "REGISTRY", "등기부 권리관계", "근저당·신탁·가압류·체납이 남으면 소유권 위험",
                "인터넷등기소 열람, 계약일·잔금일 두 번"));
        checks.add(landShare(in));
        checks.add(age(in));
        checks.add(liquidity(liquidity));
        return checks;
    }

    private RiskCheck manual(AnalysisInputs in, String code, String label, String blocks, String how) {
        Status s = parse(in.manualChecks().get(code));
        return new RiskCheck(code, label, s == null ? Status.CHECK : s,
                s == null ? "API 미제공, 직접 확인해 결과를 기록하세요" : "직접 확인함", blocks, how, Mode.MANUAL);
    }

    private RiskCheck neighborhoodUse(AnalysisInputs in) {
        BuildingFacts b = in.building();
        String code = "NEIGHBORHOOD_USE";
        String label = "용도: 근생빌라";
        String blocks = "대출·보증 거절, 주택 아님";
        String how = "건축물대장 전유부 주용도";
        if (b == null || b.mainUse() == null) {
            return withManual(in, new RiskCheck(code, label, Status.CHECK, "건축물대장 정보 없음", blocks, how, Mode.AUTO));
        }
        boolean nonResidential = b.mainUse().contains("근린생활");
        return new RiskCheck(code, label, nonResidential ? Status.BLOCK : Status.PASS, "주용도: " + b.mainUse(), blocks,
                how, Mode.AUTO);
    }

    private RiskCheck basementFlood(AnalysisInputs in) {
        String code = "BASEMENT_FLOOD";
        String label = "반지하·침수 이력";
        String blocks = "임대·매도 모두 어려움";
        String how = "층별개요의 지하층, 서울시 침수흔적도";
        boolean basement = in.floor() != null && in.floor() < 0;
        boolean flood = in.building() != null && in.building().floodHistory();
        if (basement || flood) {
            String detail = (basement ? "반지하(지하층) 세대" : "") + (basement && flood ? ", " : "")
                    + (flood ? "침수 흔적 있음" : "");
            return new RiskCheck(code, label, Status.CAUTION, detail, blocks, how, Mode.AUTO);
        }
        if (in.floor() == null) {
            return new RiskCheck(code, label, Status.CHECK, "층 정보 없음", blocks, how, Mode.AUTO);
        }
        return new RiskCheck(code, label, Status.PASS, in.floor() + "층, 침수 흔적 없음", blocks, how, Mode.AUTO);
    }

    private RiskCheck redevelopmentStage(AnalysisInputs in) {
        String code = "REDEV_STAGE";
        String label = "정비구역 단계";
        String blocks = "조합설립 뒤 매수는 현금청산 위험";
        String how = "서울시 정비사업 자료 + 직접 입력";
        if (in.zone() == null) {
            return withManual(in, new RiskCheck(code, label, Status.PASS, "정비구역 밖", blocks, how, Mode.SEMI));
        }
        Status s = in.zone().afterUnionEstablished() ? Status.BLOCK : Status.CAUTION;
        return withManual(in, new RiskCheck(code, label, s,
                in.zone().name() + " (" + in.zone().zoneType() + ", " + in.zone().stage() + ")", blocks, how, Mode.SEMI));
    }

    private RiskCheck rightsBaseDate(AnalysisInputs in) {
        String code = "RIGHTS_BASE_DATE";
        String label = "권리산정기준일";
        String blocks = "기준일 뒤 신축·지분 쪼개기는 분양권 없음";
        String how = "구역 기준일 vs 사용승인일";
        if (in.zone() == null || in.zone().rightsBaseDate() == null) {
            return withManual(in, new RiskCheck(code, label, Status.PASS,
                    in.zone() == null ? "정비구역 밖" : "기준일 미지정", blocks, how, Mode.SEMI));
        }
        LocalDate approval = in.building() == null ? null : in.building().approvalDate();
        if (approval == null) {
            return withManual(in, new RiskCheck(code, label, Status.CHECK, "사용승인일 정보 없음", blocks, how, Mode.SEMI));
        }
        boolean after = approval.isAfter(in.zone().rightsBaseDate());
        return withManual(in, new RiskCheck(code, label, after ? Status.BLOCK : Status.PASS,
                "기준일 " + in.zone().rightsBaseDate() + ", 사용승인 " + approval, blocks, how, Mode.SEMI));
    }

    private RiskCheck jeonseGuarantee(AnalysisInputs in) {
        String code = "JEONSE_126";
        String label = "전세보증 126% 한도";
        String blocks = "한도를 넘으면 세입자를 못 구함";
        String how = "공시가 × 126% vs 매수가·예정 보증금";
        if (in.officialPrice() == null) {
            return new RiskCheck(code, label, Status.CHECK, "공시가 없음", blocks, how, Mode.AUTO);
        }
        long limit = Math.round(in.officialPrice() * JEONSE_GUARANTEE_MULTIPLIER);
        Double ratio = in.effectiveJeonseRatio();
        double expectedJeonse = ratio == null ? in.askingPrice() * 0.7 : in.askingPrice() * ratio;
        String basis = in.jeonseRatioFromBuilding() ? "같은 건물" : "이 동";
        String detail = "보증 한도 " + limit + "만 원, " + basis + " 전세가율로 본 예상 전세금 " + Math.round(expectedJeonse) + "만 원"
                + (in.officialPriceEstimated() ? " (공시가 추정)" : "");
        return new RiskCheck(code, label, expectedJeonse > limit ? Status.CAUTION : Status.PASS, detail, blocks, how,
                Mode.AUTO);
    }

    private RiskCheck landShare(AnalysisInputs in) {
        String code = "LAND_SHARE";
        String label = "대지지분";
        String blocks = "땅값 판단과 재개발 권리가액의 기준";
        String how = "추정(대지면적 × 전용 비율), 등기부 대지권으로 확정";
        BuildingFacts b = in.building();
        if (b == null || b.totalUnitArea() <= 0) {
            return withManual(in, new RiskCheck(code, label, Status.CHECK, "대지면적 정보 없음", blocks, how, Mode.SEMI));
        }
        double share = b.siteArea() * in.area() / b.totalUnitArea();
        double landPpm2 = in.askingPrice() / share;
        Status s = share < 10 ? Status.CAUTION : Status.CHECK;
        return withManual(in, new RiskCheck(code, label, s,
                String.format("추정 %.1f㎡ (㎡당 땅값 %.0f만 원), 등기부 대지권으로 확정 필요", share, landPpm2), blocks, how,
                Mode.SEMI));
    }

    private RiskCheck age(AnalysisInputs in) {
        String code = "AGE";
        String label = "연식";
        String blocks = "28년 이상은 수리비, 5년 이하 신축은 분양가 거품";
        String how = "사용승인일, 신축은 주변 구축 실거래와 비교";
        Integer year = in.buildYear() != null ? in.buildYear()
                : in.building() != null && in.building().approvalDate() != null ? in.building().approvalDate().getYear()
                : null;
        if (year == null) {
            return new RiskCheck(code, label, Status.CHECK, "준공 연도 정보 없음", blocks, how, Mode.AUTO);
        }
        int age = LocalDate.now().getYear() - year;
        if (age >= OLD_BUILDING_YEARS) {
            return new RiskCheck(code, label, Status.CAUTION, age + "년차 (수리비 확인)", blocks, how, Mode.AUTO);
        }
        if (age <= NEW_BUILDING_YEARS && in.dongOldBuildingPpm2() != null
                && in.askingPpm2() > in.dongOldBuildingPpm2() * 1.3) {
            return new RiskCheck(code, label, Status.CAUTION,
                    String.format("%d년차 신축, ㎡당 가격이 주변 구축보다 %.0f%% 높음", age,
                            (in.askingPpm2() / in.dongOldBuildingPpm2() - 1) * 100), blocks, how, Mode.AUTO);
        }
        return new RiskCheck(code, label, Status.PASS, age + "년차", blocks, how, Mode.AUTO);
    }

    private RiskCheck liquidity(LiquidityScore l) {
        Status s = l.points() < 10 ? Status.CAUTION : Status.PASS;
        return new RiskCheck("LIQUIDITY", "팔기 쉬운 정도", s, String.format("%.0f / 20점, %s", l.points(), l.summary()),
                "주차·승강기·경사·평수가 나쁘면 출구가 막힘", "건축물대장 주차·승강기, 도보 경로 고도, 반경 300m 연간 거래 수",
                Mode.AUTO);
    }

    /** 반자동 항목은 사람이 기록한 결과가 있으면 그것을 우선한다. */
    private RiskCheck withManual(AnalysisInputs in, RiskCheck auto) {
        Status s = parse(in.manualChecks().get(auto.code()));
        if (s == null) {
            return auto;
        }
        return new RiskCheck(auto.code(), auto.label(), s, auto.detail() + " → 직접 확인: " + s.label(), auto.blocks(),
                auto.howToCheck(), auto.mode());
    }

    private static Status parse(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return Status.valueOf(v);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
