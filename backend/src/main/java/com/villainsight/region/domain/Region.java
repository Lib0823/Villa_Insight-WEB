package com.villainsight.region.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 행정동. 경계(geom)는 PostGIS 함수로만 다루므로 엔티티에 두지 않는다. */
@Entity
@Table(name = "region")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Region {

    @Id
    @Column(name = "adm_cd")
    private String admCd;

    private String sidoCd;
    private String sidoNm;
    private String sggCd;
    private String sggNm;
    private String admNm;
    private String fullNm;
    private Double centerLat;
    private Double centerLng;
    private Double areaM2;
}
