package com.villainsight.listing.analysis;

/** 리스크 체크 한 항목. */
public record RiskCheck(String code, String label, Status status, String detail, String blocks, String howToCheck,
                        Mode mode) {

    public enum Status {
        PASS("문제 없음"), CHECK("확인 필요"), CAUTION("주의"), BLOCK("보류 사유");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum Mode {
        AUTO("자동"), SEMI("반자동"), MANUAL("수동");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
