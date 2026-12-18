package com.villainsight.watch.domain;

import com.villainsight.listing.domain.Listing;
import java.util.List;

/** 매물 검색 조건. 비어 있는 값은 조건 없음. */
public record SearchCriteria(String sggCd, String admCd, Long maxPrice, Double minArea, Double maxArea,
                             List<String> sources) {

    public boolean matches(Listing l) {
        if (sggCd != null && !sggCd.equals(l.getSggCd())) {
            return false;
        }
        if (admCd != null && !admCd.equals(l.getAdmCd())) {
            return false;
        }
        if (maxPrice != null && (l.getAskingPrice() == null || l.getAskingPrice() > maxPrice)) {
            return false;
        }
        double area = l.getExclusiveArea() == null ? -1 : l.getExclusiveArea().doubleValue();
        if (minArea != null && area < minArea) {
            return false;
        }
        if (maxArea != null && (area < 0 || area > maxArea)) {
            return false;
        }
        return sources == null || sources.isEmpty() || sources.contains(l.getSource().name());
    }
}
