package com.villainsight.listing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "listing")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Listing {

    public enum Status {
        ACTIVE, CLOSED, HIDDEN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private ListingSource source;
    private String externalId;
    private String title;
    private String sggCd;
    private String umdNm;
    private String admCd;
    private String jibun;
    private String address;
    private String buildingName;
    private BigDecimal exclusiveArea;
    private Integer floor;
    private Integer buildYear;
    private Long askingPrice;
    private String url;
    private Double lat;
    private Double lng;
    @Enumerated(EnumType.STRING)
    private Status status;
    private OffsetDateTime closesAt;

    /** 사람이 확인하는 리스크 항목 결과 {"VIOLATION":"PASS", "REGISTRY":"CAUTION", ...}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String manualChecks;

    private String memo;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    @Builder
    public Listing(ListingSource source, String externalId, String title, String sggCd, String umdNm, String admCd,
                   String jibun, String address, String buildingName, BigDecimal exclusiveArea, Integer floor,
                   Integer buildYear, Long askingPrice, String url, Double lat, Double lng, OffsetDateTime closesAt,
                   String memo) {
        this.source = source;
        this.externalId = externalId;
        this.title = title;
        this.sggCd = sggCd;
        this.umdNm = umdNm;
        this.admCd = admCd;
        this.jibun = jibun;
        this.address = address;
        this.buildingName = buildingName;
        this.exclusiveArea = exclusiveArea;
        this.floor = floor;
        this.buildYear = buildYear;
        this.askingPrice = askingPrice;
        this.url = url;
        this.lat = lat;
        this.lng = lng;
        this.closesAt = closesAt;
        this.memo = memo;
        this.status = Status.ACTIVE;
        this.manualChecks = "{}";
        this.createdAt = OffsetDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public void updateManualChecks(String json) {
        this.manualChecks = json;
        touch();
    }

    public void updateMemo(String memo) {
        this.memo = memo;
        touch();
    }

    public void updateAskingPrice(Long price) {
        this.askingPrice = price;
        touch();
    }

    /** 수집 소스가 다시 보낸 값으로 바꾼다(회차가 넘어가면 최저가·마감·제목이 바뀐다). 닫혔던 매물은 다시 연다. */
    public boolean refresh(String title, Long askingPrice, OffsetDateTime closesAt, Integer floor) {
        boolean changed = !java.util.Objects.equals(this.title, title)
                || !java.util.Objects.equals(this.askingPrice, askingPrice)
                || !java.util.Objects.equals(this.closesAt, closesAt)
                || (floor != null && !floor.equals(this.floor))
                || this.status == Status.CLOSED;
        if (!changed) {
            return false;
        }
        this.title = title;
        if (askingPrice != null) {
            this.askingPrice = askingPrice;
        }
        this.closesAt = closesAt;
        if (floor != null) {
            this.floor = floor;
        }
        if (this.status == Status.CLOSED) {
            this.status = Status.ACTIVE;
        }
        touch();
        return true;
    }

    public void changeStatus(Status status) {
        this.status = status;
        touch();
    }

    private void touch() {
        this.updatedAt = OffsetDateTime.now();
    }
}
