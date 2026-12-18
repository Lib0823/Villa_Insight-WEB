package com.villainsight.trade.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 적재된 실거래. 쓰기는 TradeWriter(JDBC upsert)가, 읽기는 이 엔티티가 맡는다. */
@Entity
@Table(name = "real_trade")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RealTrade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private TradeKind kind;

    @Column(columnDefinition = "bpchar")
    private String dedupKey;
    private String sggCd;
    private String umdNm;
    private String admCd;
    private String jibun;
    private String buildingName;
    private String houseType;
    private Integer buildYear;
    private BigDecimal exclusiveArea;
    private BigDecimal landArea;
    private Integer floor;
    private LocalDate dealDate;
    private Long price;
    private Long deposit;
    private Long monthlyRent;
    private String contractType;
    private String dealingType;
    private boolean cancelled;
    private LocalDate cancelDate;
    private LocalDate registeredDate;
    private OffsetDateTime createdAt;

    public double pricePerM2() {
        return price == null ? 0 : price / exclusiveArea.doubleValue();
    }
}
