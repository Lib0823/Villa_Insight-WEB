package com.villainsight.watch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 관심 빌라(LISTING) 또는 관심 지역(REGION). snapshot 은 변화 감지용 직전 값. */
@Entity
@Table(name = "watch_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WatchItem {

    public enum TargetType {
        LISTING, REGION
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private TargetType targetType;
    private String targetId;
    private String note;
    private boolean inCompare;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String snapshot;

    private OffsetDateTime createdAt;

    public WatchItem(TargetType targetType, String targetId, String note, String snapshot) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.note = note;
        this.snapshot = snapshot;
        this.inCompare = true;
        this.createdAt = OffsetDateTime.now();
    }

    public void toggleCompare(boolean inCompare) {
        this.inCompare = inCompare;
    }

    public void updateSnapshot(String snapshot) {
        this.snapshot = snapshot;
    }

    public void updateNote(String note) {
        this.note = note;
    }
}
