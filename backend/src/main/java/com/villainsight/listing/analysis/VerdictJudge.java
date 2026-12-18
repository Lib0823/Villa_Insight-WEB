package com.villainsight.listing.analysis;

import com.villainsight.listing.analysis.RiskCheck.Status;
import com.villainsight.listing.analysis.Verdict.Decision;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 보류: 위반건축물·근생·조합설립 뒤 정비구역·권리산정기준일 뒤 신축·공시가 2.0배 이상 중 하나라도.
 * 조건부: 보류 사유는 없지만 '확인 필요'가 남음. 매수 검토: 확인이 끝나고 빌라 점수 70점 이상.
 */
@Component
public class VerdictJudge {

    static final double MAX_OFFICIAL_RATIO = 2.0;
    static final double BUY_SCORE = 70;

    public Verdict judge(AnalysisInputs in, List<RiskCheck> risks, VillaScore score) {
        List<String> blockers = new ArrayList<>();
        risks.stream().filter(r -> r.status() == Status.BLOCK).forEach(r -> blockers.add(r.label() + ": " + r.detail()));
        Double ratio = in.officialRatio();
        if (ratio != null && ratio >= MAX_OFFICIAL_RATIO) {
            blockers.add(String.format("공시가 %.2f배 (2.0배 이상)", ratio));
        }
        if (!blockers.isEmpty()) {
            return new Verdict(Decision.HOLD, "보류: " + blockers.getFirst(), blockers);
        }
        List<String> pending = risks.stream().filter(r -> r.status() == Status.CHECK).map(RiskCheck::label).toList();
        if (!pending.isEmpty()) {
            return new Verdict(Decision.CONDITIONAL,
                    String.format("조건부 매수 검토: %s 확인 필요 (빌라 점수 %.0f점)", String.join(", ", pending), score.total()),
                    pending);
        }
        if (score.total() >= BUY_SCORE) {
            return new Verdict(Decision.BUY_REVIEW, String.format("매수 검토: 확인 완료, 빌라 점수 %.0f점", score.total()),
                    List.of());
        }
        return new Verdict(Decision.HOLD, String.format("보류: 빌라 점수 %.0f점 (70점 미만)", score.total()),
                List.of("빌라 점수 70점 미만"));
    }
}
