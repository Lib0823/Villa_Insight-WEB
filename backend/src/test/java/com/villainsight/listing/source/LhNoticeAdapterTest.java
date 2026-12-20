package com.villainsight.listing.source;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class LhNoticeAdapterTest {

    @Test
    void 서울_분양_접수중_공고만_남긴다() {
        var root = JsonMapper.builder().build().readTree("""
                [{"dsSch":[{}]},{"dsList":[
                  {"PAN_ID":"1","CNP_CD_NM":"서울특별시","UPP_AIS_TP_CD":"05","AIS_TP_CD_NM":"공공분양","PAN_NM":"서울 A블록 분양","PAN_SS":"공고중","CLSG_DT":"2027.01.10","DTL_URL":"https://apply.lh.or.kr/x"},
                  {"PAN_ID":"2","CNP_CD_NM":"서울특별시","UPP_AIS_TP_CD":"06","PAN_NM":"행복주택","PAN_SS":"공고중"},
                  {"PAN_ID":"3","CNP_CD_NM":"경기도","UPP_AIS_TP_CD":"05","PAN_NM":"경기 분양","PAN_SS":"공고중"},
                  {"PAN_ID":"5","CNP_CD_NM":"전국","UPP_AIS_TP_CD":"01","PAN_NM":"자족시설용지","PAN_SS":"공고중"},
                  {"PAN_ID":"4","CNP_CD_NM":"서울특별시","UPP_AIS_TP_CD":"05","PAN_NM":"마감","PAN_SS":"접수마감"}]},{"resHeader":[{"SS_CODE":"Y"}]}]
                """);
        var drafts = LhNoticeAdapter.parse(root);
        assertThat(drafts).hasSize(1);
        assertThat(drafts.getFirst().title()).isEqualTo("[LH 공공분양] 서울 A블록 분양");
        assertThat(drafts.getFirst().closesAt().getDayOfMonth()).isEqualTo(10);
    }
}
