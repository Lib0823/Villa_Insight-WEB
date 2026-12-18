package com.villainsight.listing.source;

import com.villainsight.listing.domain.ListingSource;
import java.util.List;

/**
 * 매물 소스 하나 = 어댑터 하나. 새 소스(유료 제휴 등)는 이 인터페이스 구현만 추가하면 된다.
 */
public interface ListingSourceAdapter {

    ListingSource source();

    List<ListingDraft> fetch();
}
