package com.villainsight.listing.source;

import com.villainsight.listing.domain.ListingSource;
import com.villainsight.trade.infra.PublicDataHttp;
import com.villainsight.trade.infra.PublicDataXml;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 온비드 공매 물건(한국자산관리공사, 공공데이터포털 키). 주거용 건물 중 다세대·연립만 남긴다.
 * 응답 필드는 키 발급 후 실제 응답으로 한 번 확인한다(README).
 */
@Slf4j
@RequiredArgsConstructor
public class OnbidListingAdapter implements ListingSourceAdapter {

    private static final String BASE_URL = "http://openapi.onbid.co.kr";
    private static final String PATH = "/openapi/services/KamcoPblsalThingInquireSvc/getKamcoPbctCltrList";
    private static final DateTimeFormatter CLOSE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private final PublicDataHttp http;
    private final List<String> sidoNames;

    @Override
    public ListingSource source() {
        return ListingSource.ONBID;
    }

    @Override
    public List<ListingDraft> fetch() {
        List<ListingDraft> drafts = new ArrayList<>();
        for (String sido : sidoNames) {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("numOfRows", "200");
            params.put("pageNo", "1");
            params.put("DPSL_MTD_CD", "0001");
            params.put("CTGR_HIRK_ID", "10000");
            params.put("CTGR_HIRK_ID_MID", "10100");
            params.put("SIDO", sido);
            for (Map<String, String> item : PublicDataXml.parse(http.get(BASE_URL, PATH, params)).items()) {
                String usage = item.getOrDefault("CTGR_FULL_NM", "") + item.getOrDefault("CLTR_NM", "");
                if (!(usage.contains("다세대") || usage.contains("연립") || usage.contains("빌라"))) {
                    continue;
                }
                drafts.add(ListingDraft.builder()
                        .externalId(item.getOrDefault("CLTR_NO", "") + "-" + item.getOrDefault("PBCT_NO", ""))
                        .title("[공매] " + item.getOrDefault("CLTR_NM", "온비드 물건"))
                        .address(item.get("LDNM_ADRS"))
                        .askingPrice(toManwon(item.get("MIN_BID_PRC")))
                        .url("https://www.onbid.co.kr")
                        .closesAt(parseClose(item.get("PBCT_CLS_DTM")))
                        .build());
            }
        }
        return drafts;
    }

    private static Long toManwon(String won) {
        if (won == null || won.isBlank()) {
            return null;
        }
        return Long.parseLong(won.replace(",", "").trim()) / 10_000;
    }

    private static OffsetDateTime parseClose(String v) {
        if (v == null || v.length() < 12) {
            return null;
        }
        return LocalDateTime.parse(v.substring(0, 12), CLOSE_FORMAT).atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime();
    }
}
