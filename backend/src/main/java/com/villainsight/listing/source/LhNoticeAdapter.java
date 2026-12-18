package com.villainsight.listing.source;

import com.villainsight.listing.domain.ListingSource;
import com.villainsight.trade.infra.PublicDataHttp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * LH 분양·임대·매각 공고 (한국토지주택공사, 공공데이터포털). 응답은 JSON 배열.
 * 응답 필드는 키 발급 후 실제 응답으로 한 번 확인한다(README).
 */
@RequiredArgsConstructor
public class LhNoticeAdapter implements ListingSourceAdapter {

    private static final String PATH = "/B552555/lhLeaseNoticeInfo1/lhLeaseNoticeInfo1";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    private final PublicDataHttp http;
    private final JsonMapper mapper;

    @Override
    public ListingSource source() {
        return ListingSource.LH;
    }

    @Override
    public List<ListingDraft> fetch() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("PG_SZ", "100");
        params.put("PAGE", "1");
        params.put("PAN_NT_ST_DT", LocalDate.now().minusDays(30).format(DATE));
        params.put("PAN_ED_DT", LocalDate.now().plusDays(60).format(DATE));
        JsonNode root = mapper.readTree(http.get(PATH, params));
        List<ListingDraft> drafts = new ArrayList<>();
        for (JsonNode block : root) {
            for (JsonNode item : block.path("dsList")) {
                String id = item.path("PAN_ID").asString();
                if (id.isBlank()) {
                    continue;
                }
                drafts.add(ListingDraft.builder()
                        .externalId(id)
                        .title("[LH] " + item.path("PAN_NM").asString())
                        .address(item.path("CNP_CD_NM").asString())
                        .url(item.path("DTL_URL").asString())
                        .build());
            }
        }
        return drafts;
    }
}
