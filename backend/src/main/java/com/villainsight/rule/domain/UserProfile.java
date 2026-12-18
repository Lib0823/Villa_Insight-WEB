package com.villainsight.rule.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 내 조건. 한 번만 입력하고 시뮬레이션·규정·알림이 같은 값을 쓴다. */
@Entity
@Table(name = "user_profile")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserProfile {

    public static final long SINGLETON_ID = 1L;

    public enum HouseHolding {
        NONE("없음"), OFFICETEL_1("주거용 오피스텔 1채"), HOUSE_1("주택 1채"), HOUSE_2_PLUS("2채 이상");

        private final String label;

        HouseHolding(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum OfficetelDisposal {
        BEFORE_PURCHASE("빌라 사기 전"), WITHIN_3Y_AFTER("산 뒤 3년 안"), KEEP("계속 보유");

        private final String label;

        OfficetelDisposal(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum PriceBand {
        UNDER_6("6억 이하"), FROM_6_TO_9("6~9억");

        private final String label;

        PriceBand(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum HoldPlan {
        LIVE_2Y_THEN_RENT("2년 거주 후 임대"), LIVE_ALWAYS("계속 실거주"), RENT_NOW("바로 임대");

        private final String label;

        HoldPlan(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum FirstTimeBuyer {
        YES("예"), NO("아니오"), UNKNOWN("모름");

        private final String label;

        FirstTimeBuyer(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    @Id
    private Long id;

    @Enumerated(EnumType.STRING)
    private HouseHolding houseHolding;
    @Enumerated(EnumType.STRING)
    private OfficetelDisposal officetelDisposal;
    @Enumerated(EnumType.STRING)
    private PriceBand priceBand;
    @Enumerated(EnumType.STRING)
    private HoldPlan holdPlan;
    @Enumerated(EnumType.STRING)
    private FirstTimeBuyer firstTimeBuyer;
    private Long annualIncome;
    private OffsetDateTime updatedAt;

    public void update(HouseHolding houseHolding, OfficetelDisposal officetelDisposal, PriceBand priceBand,
                       HoldPlan holdPlan, FirstTimeBuyer firstTimeBuyer, Long annualIncome) {
        this.houseHolding = houseHolding;
        this.officetelDisposal = officetelDisposal;
        this.priceBand = priceBand;
        this.holdPlan = holdPlan;
        this.firstTimeBuyer = firstTimeBuyer;
        this.annualIncome = annualIncome;
        this.updatedAt = OffsetDateTime.now();
    }

    /** 취득세·대출에서 오피스텔이 주택 수에 들어가는지. 처분을 빌라 사기 전에 하면 무주택으로 본다. */
    public int effectiveHouseCountAtPurchase() {
        return switch (houseHolding) {
            case NONE -> 0;
            case OFFICETEL_1 -> officetelDisposal == OfficetelDisposal.BEFORE_PURCHASE ? 0 : 1;
            case HOUSE_1 -> 1;
            case HOUSE_2_PLUS -> 2;
        };
    }

    /** 일시적 2주택(3년 안 처분)으로 1주택 세율을 받는지. */
    public boolean temporaryTwoHouse() {
        return effectiveHouseCountAtPurchase() == 1 && officetelDisposal == OfficetelDisposal.WITHIN_3Y_AFTER;
    }
}
