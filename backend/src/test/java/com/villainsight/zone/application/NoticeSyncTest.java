package com.villainsight.zone.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.villainsight.zone.application.NoticeSync.RegionRef;
import com.villainsight.zone.application.NoticeSync.ZoneRef;
import com.villainsight.zone.infra.VworldGeocoder;
import com.villainsight.zone.source.NoticeDraft;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class NoticeSyncTest {

    @Test
    void matchesZonesByProjectCodeOrFullName() {
        List<ZoneRef> zones = List.of(new ZoneRef(1, "신당10구역", null), new ZoneRef(2, "1구역", null),
                new ZoneRef(3, "다른구역이름", "P9"));
        NoticeDraft d = new NoticeDraft("n", "토지거래허가구역 지정", "대상: 신당 10구역, 1구역 일대", "서울시",
                LocalDate.now(), null, "P9");
        assertThat(NoticeSync.matchZones(d, zones)).containsExactly(1L, 3L);
    }

    @Test
    void matchesRegionOnlyWithDistrictName() {
        List<RegionRef> regions = List.of(new RegionRef("A", "관악구", "인헌동"), new RegionRef("B", "중구", "신당동"));
        assertThat(NoticeSync.matchRegions("관악구 인헌동 일대 모아타운", regions)).containsExactly("A");
        assertThat(NoticeSync.matchRegions("신당동 일대", regions)).isEmpty();
    }

    @Test
    void approximateRadiusFollowsArea() {
        assertThat(RedevelopmentZoneSync.radius(null)).isEqualTo(RedevelopmentZoneSync.DEFAULT_RADIUS_M);
        assertThat(RedevelopmentZoneSync.radius(Math.PI * 200 * 200)).isEqualTo(200.0, org.assertj.core.data.Offset.offset(0.01));
        assertThat(RedevelopmentZoneSync.radius(10.0)).isEqualTo(RedevelopmentZoneSync.MIN_RADIUS_M);
    }

    @Test
    void parcelAddressDropsBeonjiIlDae() {
        assertThat(VworldGeocoderAccess.parcel("성동구 하왕십리동 890번지 일대")).contains("성동구 하왕십리동 890");
        assertThat(VworldGeocoderAccess.parcel("태평로2가 43일대")).contains("태평로2가 43");
        assertThat(VworldGeocoderAccess.parcel("주소 없음")).isEmpty();
    }

    /** VworldGeocoder.parcelAddress 는 패키지 밖이라 같은 패키지의 테스트에서 부른다. */
    static final class VworldGeocoderAccess {
        static java.util.Optional<String> parcel(String s) {
            return com.villainsight.zone.infra.VworldGeocoderTestAccess.parcel(s);
        }
    }
}
