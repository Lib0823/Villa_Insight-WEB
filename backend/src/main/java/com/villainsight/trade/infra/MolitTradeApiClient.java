package com.villainsight.trade.infra;

import com.villainsight.trade.domain.TradeKind;
import com.villainsight.trade.domain.TradeRecord;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

/**
 * 국토교통부 실거래가 API (공공데이터포털). 응답 필드는 2024년 개편 이후의 영문 필드명 기준.
 * 엔드포인트가 바뀌면 ENDPOINTS 만 고치면 된다.
 */
@Slf4j
public class MolitTradeApiClient implements TradeSourceClient {

    static final Map<TradeKind, String> ENDPOINTS = new EnumMap<>(Map.of(
            TradeKind.VILLA_SALE, "/1613000/RTMSDataSvcRHTrade2/getRTMSDataSvcRHTrade2",
            TradeKind.VILLA_RENT, "/1613000/RTMSDataSvcRHRent/getRTMSDataSvcRHRent",
            TradeKind.APT_SALE, "/1613000/RTMSDataSvcAptTrade/getRTMSDataSvcAptTrade",
            TradeKind.OFFICETEL_SALE, "/1613000/RTMSDataSvcOffiTrade/getRTMSDataSvcOffiTrade",
            TradeKind.OFFICETEL_RENT, "/1613000/RTMSDataSvcOffiRent/getRTMSDataSvcOffiRent"));

    private static final DateTimeFormatter YM = DateTimeFormatter.ofPattern("yyyyMM");
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("yy.MM.dd");

    private final PublicDataHttp http;
    private final int pageSize;

    public MolitTradeApiClient(PublicDataHttp http, int pageSize) {
        this.http = http;
        this.pageSize = pageSize;
    }

    @Override
    public List<TradeRecord> fetch(TradeKind kind, String lawdCd, YearMonth dealYm) {
        List<TradeRecord> result = new ArrayList<>();
        int page = 1;
        while (true) {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("LAWD_CD", lawdCd);
            params.put("DEAL_YMD", dealYm.format(YM));
            params.put("pageNo", String.valueOf(page));
            params.put("numOfRows", String.valueOf(pageSize));
            PublicDataXml.Page p = PublicDataXml.parse(http.get(ENDPOINTS.get(kind), params));
            for (Map<String, String> item : p.items()) {
                try {
                    result.add(toRecord(kind, lawdCd, item));
                } catch (RuntimeException e) {
                    log.warn("실거래 항목 변환 실패 {} {}: {}", kind, item, e.getMessage());
                }
            }
            if (page * pageSize >= p.totalCount() || p.items().isEmpty()) {
                return result;
            }
            page++;
        }
    }

    static TradeRecord toRecord(TradeKind kind, String lawdCd, Map<String, String> f) {
        String name = firstNonBlank(f.get("mhouseNm"), f.get("aptNm"), f.get("offiNm"));
        return TradeRecord.builder()
                .kind(kind)
                .sggCd(firstNonBlank(f.get("sggCd"), lawdCd))
                .umdNm(f.getOrDefault("umdNm", "").trim())
                .jibun(blankToNull(f.get("jibun")))
                .buildingName(name)
                .houseType(blankToNull(f.get("houseType")))
                .buildYear(toInt(f.get("buildYear")))
                .exclusiveArea(new BigDecimal(f.get("excluUseAr").trim()))
                .landArea(toDecimal(f.get("landAr")))
                .floor(toInt(f.get("floor")))
                .dealDate(LocalDate.of(toInt(f.get("dealYear")), toInt(f.get("dealMonth")), toInt(f.get("dealDay"))))
                .price(toMoney(f.get("dealAmount")))
                .deposit(toMoney(f.get("deposit")))
                .monthlyRent(toMoney(f.get("monthlyRent")))
                .contractType(blankToNull(f.get("contractType")))
                .dealingType(blankToNull(f.get("dealingGbn")))
                .cancelled("O".equalsIgnoreCase(f.getOrDefault("cdealType", "").trim()))
                .cancelDate(toShortDate(f.get("cdealDay")))
                .registeredDate(toShortDate(f.get("rgstDate")))
                .build();
    }

    static Long toMoney(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        return Long.parseLong(v.replace(",", "").trim());
    }

    private static Integer toInt(String v) {
        return v == null || v.isBlank() ? null : Integer.parseInt(v.trim());
    }

    private static BigDecimal toDecimal(String v) {
        return v == null || v.isBlank() ? null : new BigDecimal(v.trim());
    }

    private static LocalDate toShortDate(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(v.trim(), SHORT_DATE);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }
}
