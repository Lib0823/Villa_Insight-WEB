package com.villainsight.zone.infra;

import com.villainsight.geo.KakaoGeocoder;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 정비구역 대표 지번 → [경도, 위도]. 브이월드 키가 있으면 브이월드, 없으면 카카오 주소 검색. */
@Component
@RequiredArgsConstructor
public class ZoneGeocoder {

    private final VworldGeocoder vworld;
    private final KakaoGeocoder kakao;

    public boolean available() {
        return vworld.available() || kakao.available();
    }

    public Optional<double[]> locate(String location) {
        if (vworld.available()) {
            return vworld.locate(location);
        }
        return VworldGeocoder.parcelAddress(location)
                .flatMap(parcel -> kakao.locate("서울특별시 " + parcel))
                .map(p -> new double[] {p.lng(), p.lat()});
    }
}
