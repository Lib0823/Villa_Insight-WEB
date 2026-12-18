package com.villainsight.rule.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 세금·규제 규정 한 건. 규정은 코드가 아니라 데이터다(V2 시드, 관리 화면에서 갱신). */
@Entity
@Table(name = "rule")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Rule {

    public static final int RECHECK_MONTHS = 6;

    @Id
    private Long id;

    private String code;
    /** RULE: 일반 규정, CONFLICT: 계획 충돌 경고. */
    private String kind;
    /** ACQUIRE, LOAN, HOLD, SELL, REDEV, CONTRACT. */
    private String stage;
    private String title;
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String condition;

    private String myCaseTemplate;
    /** INFO, WARN, DANGER. */
    private String severity;
    private String legalBasis;
    private String sourceUrl;
    private String tags;
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;
    private LocalDate lastVerified;

    public boolean needsRecheck(LocalDate today) {
        return lastVerified.plusMonths(RECHECK_MONTHS).isBefore(today);
    }

    public boolean isActive(LocalDate today) {
        return (effectiveFrom == null || !effectiveFrom.isAfter(today))
                && (effectiveTo == null || !effectiveTo.isBefore(today));
    }

    public boolean isConflict() {
        return "CONFLICT".equals(kind);
    }

    public void markVerified(LocalDate date) {
        this.lastVerified = date;
    }
}
