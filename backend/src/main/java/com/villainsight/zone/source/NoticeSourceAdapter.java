package com.villainsight.zone.source;

import java.util.List;

/**
 * 고시·공고 출처 하나 = 어댑터 하나. 자치구 고시공고 API 등 새 출처는 이 인터페이스만 구현해 빈으로 등록한다.
 */
public interface NoticeSourceAdapter {

    /** zone_notice.source 에 들어가는 출처 코드. */
    String source();

    /** 키 등 설정이 있어 호출할 수 있는가. */
    boolean available();

    /** 최근 고시·공고 (최신순). 투자와 무관한 글은 적재 단계에서 거른다. */
    List<NoticeDraft> fetchRecent();
}
