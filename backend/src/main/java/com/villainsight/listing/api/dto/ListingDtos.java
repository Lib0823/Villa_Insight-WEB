package com.villainsight.listing.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;

public final class ListingDtos {

    private ListingDtos() {
    }

    public record ListingItem(Long id, String source, String sourceLabel, String title, String admCd, String address,
                              String buildingName, BigDecimal exclusiveArea, Integer floor, Integer buildYear,
                              Long askingPrice, String url, Double lat, Double lng, OffsetDateTime closesAt,
                              OffsetDateTime createdAt, String status, boolean watched) {
    }

    /** 직접 등록(중개사 연락, 임장) 또는 클립(다른 사이트 매물 한 건 저장). */
    public record ListingCreate(@NotBlank String address, String buildingName, @Positive BigDecimal exclusiveArea,
                                Integer floor, Integer buildYear, @Positive Long askingPrice, String url, String memo,
                                boolean clip, String auctionCaseNo) {
    }

    /** 다른 사이트 매물 화면에서 복사한 글과 링크. */
    public record PasteRequest(String text, String url) {
    }

    public record ManualChecksUpdate(Map<String, String> checks) {
    }

    public record MemoUpdate(String memo) {
    }

    public record ExternalLink(String name, String url) {
    }
}
