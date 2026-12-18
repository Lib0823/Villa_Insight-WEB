package com.villainsight.zone.source;

import java.util.List;

/** 정비구역 출처 하나 = 어댑터 하나. 경계를 주는 출처가 생기면 geometryJson 을 채워 반환하면 된다. */
public interface ZoneSourceAdapter {

    String source();

    boolean available();

    List<ZoneDraft> fetch();
}
