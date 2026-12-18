package com.villainsight.zone.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ZoneLayerTest {

    @Test
    void mapsZoningNamesFromVworld() {
        assertThat(ZoneLayer.fromZoningName("제1종일반주거지역")).isEqualTo(ZoneLayer.RESIDENTIAL_1);
        assertThat(ZoneLayer.fromZoningName("제2종 일반주거지역")).isEqualTo(ZoneLayer.RESIDENTIAL_2);
        assertThat(ZoneLayer.fromZoningName("준주거지역")).isEqualTo(ZoneLayer.SEMI_RESIDENTIAL);
        assertThat(ZoneLayer.fromZoningName("일반상업지역")).isEqualTo(ZoneLayer.OTHER_ZONING);
        assertThat(ZoneLayer.fromZoningName(null)).isEqualTo(ZoneLayer.OTHER_ZONING);
    }

    @Test
    void mapsRedevelopmentZoneTypes() {
        assertThat(ZoneLayer.fromZoneType("모아타운")).isEqualTo(ZoneLayer.MOA_TOWN);
        assertThat(ZoneLayer.fromZoneType("가로주택정비")).isEqualTo(ZoneLayer.REDEVELOPMENT);
    }

    @Test
    void onlyVworldLayersArePlanningZones() {
        assertThat(ZoneLayer.planningLayers()).contains(ZoneLayer.GREENBELT, ZoneLayer.RESIDENTIAL_2)
                .doesNotContain(ZoneLayer.MOA_TOWN, ZoneLayer.LAND_PERMIT, ZoneLayer.NEW_SUPPLY);
    }
}
