package com.villainsight.watch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "alert")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Alert {

    public enum Type {
        NEW_LISTING, REGION_TRADES, SCORE_CHANGE, VERDICT_CHANGE, RULE_RECHECK
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private Type alertType;
    private String title;
    private String body;
    private String link;
    private String dedupKey;
    @Column(name = "is_read")
    private boolean read;
    private OffsetDateTime createdAt;

    public void markRead() {
        this.read = true;
    }
}
