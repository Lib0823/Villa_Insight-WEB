package com.villainsight.listing.analysis;

import java.util.List;

/** 판정 한 줄. 점수보다 규칙이 먼저다. */
public record Verdict(Decision decision, String headline, List<String> reasons) {

    public enum Decision {
        BUY_REVIEW("매수 검토"), CONDITIONAL("조건부 매수 검토"), HOLD("보류");

        private final String label;

        Decision(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
