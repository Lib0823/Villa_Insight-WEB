package com.villainsight.trade.domain;

import com.villainsight.common.util.Hashes;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Builder;

/**
 * 외부 소스(국토부 API, 샘플)에서 받은 실거래 한 건을 정규화한 값. 금액 단위는 만 원.
 */
@Builder(toBuilder = true)
public record TradeRecord(
        TradeKind kind,
        String sggCd,
        String umdNm,
        String jibun,
        String buildingName,
        String houseType,
        Integer buildYear,
        BigDecimal exclusiveArea,
        BigDecimal landArea,
        Integer floor,
        LocalDate dealDate,
        Long price,
        Long deposit,
        Long monthlyRent,
        String contractType,
        String dealingType,
        boolean cancelled,
        LocalDate cancelDate,
        LocalDate registeredDate) {

    /**
     * 실거래에는 고유 ID가 없어 법정동+지번+면적+층+계약일+금액으로 중복을 막는다.
     * 해제(취소) 신고는 같은 키로 다시 들어오므로 해제 여부는 키에 넣지 않는다.
     */
    public String dedupKey() {
        return Hashes.sha256(
                sggCd, umdNm, nullToEmpty(jibun), exclusiveArea.stripTrailingZeros().toPlainString(),
                String.valueOf(floor), dealDate.toString(),
                String.valueOf(price), String.valueOf(deposit), String.valueOf(monthlyRent));
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
