package com.villainsight.zone.source;

import com.villainsight.common.config.AppProperties;
import com.villainsight.zone.infra.SeoulOpenApiClient;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 서울시 도시계획 결정고시 정보 (열린데이터광장 OA-20283, 서비스 upisAnnouncement, 일간 갱신, 최신순).
 * 정비구역 지정·변경, 재정비촉진계획 같은 "서울특별시고시"는 일반 고시공고 게시판이 아니라 여기에 온다.
 * PRJC_CD 가 정비사업 현황(upisRebuild)과 같아 어느 구역의 고시인지 바로 안다.
 */
@Component
@RequiredArgsConstructor
public class SeoulUpisAnnouncementAdapter implements NoticeSourceAdapter {

    static final String SERVICE = "upisAnnouncement";
    /** 서울도시공간포털 결정고시 목록. 고시별 고유 주소가 공개돼 있지 않아 목록으로 보낸다. */
    static final String LIST_URL = "https://urban.seoul.go.kr/view/html/PMNU9020000000";

    private final SeoulOpenApiClient client;
    private final AppProperties properties;

    @Override
    public String source() {
        return "SEOUL_DECISION";
    }

    @Override
    public boolean available() {
        return client.available();
    }

    @Override
    public List<NoticeDraft> fetchRecent() {
        return toDrafts(client.rows(SERVICE, properties.seoul().noticeScan()));
    }

    static List<NoticeDraft> toDrafts(List<JsonNode> rows) {
        List<NoticeDraft> drafts = new ArrayList<>();
        for (JsonNode r : rows) {
            String id = r.path("ANCMNT_MNG_CD").asString("");
            LocalDate date = date(r.path("ANCMNT_YMD").asString(""));
            if (id.isEmpty() || date == null) {
                continue;
            }
            String no = r.path("ANCMNT_NO").asString("");
            String title = r.path("TTL").asString("").trim();
            drafts.add(new NoticeDraft(id, no.isEmpty() ? title : title + " (고시 제" + no + "호)",
                    r.path("CN").asString(""), r.path("ANCMNT_INST").asString(""), date, LIST_URL,
                    r.path("PRJC_CD").asString("")));
        }
        return drafts;
    }

    private static LocalDate date(String s) {
        try {
            return s.length() >= 10 ? LocalDate.parse(s.substring(0, 10)) : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
