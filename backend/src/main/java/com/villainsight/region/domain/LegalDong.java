package com.villainsight.region.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 법정동(시군구 + 읍면동 이름) → 행정동 매핑. */
@Entity
@Table(name = "legal_dong")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LegalDong {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String sggCd;
    private String umdNm;
    private String admCd;

    public LegalDong(String sggCd, String umdNm, String admCd) {
        this.sggCd = sggCd;
        this.umdNm = umdNm;
        this.admCd = admCd;
    }
}
