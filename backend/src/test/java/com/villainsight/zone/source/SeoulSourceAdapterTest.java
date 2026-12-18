package com.villainsight.zone.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 열린데이터광장 sample 응답(2026-12-18)의 필드 구조로 만든 행. */
class SeoulSourceAdapterTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    private List<JsonNode> rows(String json) {
        List<JsonNode> rows = new ArrayList<>();
        mapper.readTree(json).forEach(rows::add);
        return rows;
    }

    @Test
    void upisRebuildKeepsLatestDecisionPerZoneAndDropsReleasedAndOld() {
        List<JsonNode> rows = rows("""
                [
                 {"RPT_MNG_CD":"11000AGZ201503010001","PRJC_CD":"P1","RPT_TYPE":"신규","MCLSF":"정비구역",
                  "SCLSF":"주택재개발사업지구","PSTN_NM":"성동구 하왕십리동 890번지 일대","RGN_NM":"하왕십리 1구역",
                  "AREA_EXS":"","AREA_CHG_AFTR":"63270"},
                 {"RPT_MNG_CD":"11000AGZ202001010001","PRJC_CD":"P2","RPT_TYPE":"변경","MCLSF":"정비구역",
                  "SCLSF":"주택재개발사업지구","PSTN_NM":"성동구 하왕십리동 890번지 일대","RGN_NM":"하왕십리1구역",
                  "AREA_EXS":"63270","AREA_CHG_AFTR":"64000"},
                 {"RPT_MNG_CD":"11000AGZ202201010001","PRJC_CD":"P3","RPT_TYPE":"해제","MCLSF":"정비구역",
                  "SCLSF":"주택재건축사업지구","PSTN_NM":"강북구 미아동 1","RGN_NM":"미아9구역",
                  "AREA_CHG_AFTR":"1000"},
                 {"RPT_MNG_CD":"11000AGZ198504030001","PRJC_CD":"P4","RPT_TYPE":"신규","MCLSF":"정비구역",
                  "SCLSF":"도시환경정비사업지구","PSTN_NM":"소공동 17번지일대","RGN_NM":"소공4-1도시환경정비지구"},
                 {"RPT_MNG_CD":"11000AGZ202301010001","PRJC_CD":"P5","RPT_TYPE":"신규","MCLSF":"도시개발구역",
                  "SCLSF":"도시개발구역","PSTN_NM":"강서구 마곡동","RGN_NM":"마곡도시개발구역"}
                ]
                """);
        List<ZoneDraft> drafts = SeoulUpisRebuildAdapter.toDrafts(rows, 2010);
        assertThat(drafts).hasSize(1);
        ZoneDraft d = drafts.get(0);
        assertThat(d.projectCode()).isEqualTo("P2");
        assertThat(d.zoneType()).isEqualTo("재개발");
        assertThat(d.areaM2()).isEqualTo(64000.0);
        assertThat(d.sourceId()).isEqualTo("하왕십리1구역");
    }

    @Test
    void announcementCarriesProjectCodeAndNumber() {
        List<NoticeDraft> drafts = SeoulUpisAnnouncementAdapter.toDrafts(rows("""
                [{"ANCMNT_MNG_CD":"11000NTC202612080004","PRJC_CD":"11000PPL202612080004","ANCMNT_NO":"2026-680",
                  "ANCMNT_YMD":"2026-12-03T00:00:00.000","ANCMNT_INST":"서울특별시",
                  "TTL":"미아중심재정비촉진지구 재정비촉진계획(강북5구역)변경 및 지형도면 고시","CN":"본문"}]
                """));
        assertThat(drafts).singleElement().satisfies(d -> {
            assertThat(d.projectCode()).isEqualTo("11000PPL202612080004");
            assertThat(d.title()).endsWith("(고시 제2026-680호)");
            assertThat(d.publishedOn()).hasToString("2026-12-03");
        });
    }

    @Test
    void noticeBoardBuildsDetailUrl() {
        List<NoticeDraft> drafts = SeoulNoticeAdapter.toDrafts(rows("""
                [{"BOARD_ID":"472432.0","TITLE":"토지거래허가구역 지정 공고","CONTENTS":"본문","ORGAN":"서울시",
                  "CREATE_DATE":"2026-12-17"},
                 {"BOARD_ID":"","TITLE":"빈 아이디","CREATE_DATE":"2026-12-17"}]
                """));
        assertThat(drafts).singleElement().satisfies(d -> {
            assertThat(d.externalId()).isEqualTo("472432");
            assertThat(d.url()).endsWith("nttNo=472432");
        });
    }
}
