package com.villainsight.zone.infra;

import java.util.Optional;

/** 다른 패키지 테스트에서 VworldGeocoder 의 주소 정리 로직을 부르기 위한 통로. */
public final class VworldGeocoderTestAccess {

    private VworldGeocoderTestAccess() {
    }

    public static Optional<String> parcel(String location) {
        return VworldGeocoder.parcelAddress(location);
    }
}
