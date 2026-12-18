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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 저장한 검색 조건. 새 매물이 맞으면 알림. criteria 는 SearchCriteria JSON. */
@Entity
@Table(name = "saved_search")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SavedSearch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String criteria;

    private OffsetDateTime createdAt;

    public SavedSearch(String name, String criteria) {
        this.name = name;
        this.criteria = criteria;
        this.createdAt = OffsetDateTime.now();
    }
}
