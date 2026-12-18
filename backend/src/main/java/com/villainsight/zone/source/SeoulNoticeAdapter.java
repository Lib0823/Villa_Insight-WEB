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
 * 서울시 고시공고 (열린데이터광장 OA-23050, 서비스 tvvWcmBoardB0277New). 서울시 누리집 고시·공고 게시판과 같은 내용이고
 * 최신순으로 온다. 본문(CONTENTS)이 같이 와서 화면을 긁지 않아도 된다(seoul.go.kr robots.txt 는 게시판 수집을 막는다).
 */
@Component
@RequiredArgsConstructor
public class SeoulNoticeAdapter implements NoticeSourceAdapter {

    static final String SERVICE = "tvvWcmBoardB0277New";
    static final String VIEW_URL = "https://www.seoul.go.kr/news/news_notice.do?bbsNo=277&nttNo=";

    private final SeoulOpenApiClient client;
    private final AppProperties properties;

    @Override
    public String source() {
        return "SEOUL_NOTICE";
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
            String id = r.path("BOARD_ID").asString("").replaceAll("\\.0+$", "");
            LocalDate date = date(r.path("CREATE_DATE").asString(""));
            if (id.isEmpty() || date == null) {
                continue;
            }
            drafts.add(new NoticeDraft(id, r.path("TITLE").asString("").trim(), r.path("CONTENTS").asString(""),
                    r.path("ORGAN").asString(""), date, VIEW_URL + id, null));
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
