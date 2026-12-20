package com.villainsight.zone.infra;

import static org.assertj.core.api.Assertions.assertThat;

import com.villainsight.common.config.AppProperties;
import com.villainsight.zone.domain.ZoneLayer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import tools.jackson.databind.json.JsonMapper;

class VworldZoneClientTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final VworldZoneClient client = newClient();

    private VworldZoneClient newClient() {
        AppProperties props = Mockito.mock(AppProperties.class);
        Mockito.when(props.vworld()).thenReturn(
                new AppProperties.Vworld("", "http://localhost", "https://api.vworld.kr/req/data", 1000, "-"));
        return new VworldZoneClient(props, mapper);
    }

    @Test
    void splitsUrbanAreaByZoningName() {
        var feature = mapper.readTree("""
                {"type":"Feature","id":"LT_C_UQ111.42",
                 "properties":{"uname":"제2종일반주거지역","sido_name":"서울특별시","sigg_name":"관악구"},
                 "geometry":{"type":"MultiPolygon","coordinates":[[[[126.9,37.4],[126.91,37.4],[126.91,37.41],[126.9,37.4]]]]}}
                """);

        var zone = client.toFeature("LT_C_UQ111", feature).orElseThrow();

        assertThat(zone.layer()).isEqualTo(ZoneLayer.RESIDENTIAL_2);
        assertThat(zone.sourceId()).isEqualTo("LT_C_UQ111:LT_C_UQ111.42");
        assertThat(zone.name()).isEqualTo("제2종일반주거지역");
    }

    @Test
    void dropsUrbanAreaWithoutZoningName() {
        var feature = mapper.readTree("""
                {"type":"Feature","id":"x","properties":{"uname":null},"geometry":{"type":"Point","coordinates":[0,0]}}
                """);

        assertThat(client.toFeature("LT_C_UQ111", feature)).isEmpty();
    }

    @Test
    void usesPlanNameForUrbanPlanningLayers() {
        var feature = mapper.readTree("""
                {"type":"Feature","id":"p1","properties":{"dgm_nm":"봉천지구단위계획구역"},
                 "geometry":{"type":"Point","coordinates":[0,0]}}
                """);

        var zone = client.toFeature("LT_C_UPISUQ161", feature).orElseThrow();

        assertThat(zone.layer()).isEqualTo(ZoneLayer.DISTRICT_PLAN);
        assertThat(zone.name()).isEqualTo("봉천지구단위계획구역");
    }

    @Test
    void keepsOnlyRealUrbanNatureParksFromParkLayer() {
        var park = mapper.readTree("""
                {"type":"Feature","id":"a","properties":{"uname":"근린공원"},"geometry":{"type":"Point","coordinates":[0,0]}}
                """);
        var naturePark = mapper.readTree("""
                {"type":"Feature","id":"b","properties":{"uname":"도시자연공원구역"},"geometry":{"type":"Point","coordinates":[0,0]}}
                """);

        assertThat(client.toFeature("LT_C_UQ162", park)).isEmpty();
        assertThat(client.toFeature("LT_C_UQ162", naturePark).orElseThrow().layer())
                .isEqualTo(ZoneLayer.URBAN_NATURE_PARK);
    }
}
