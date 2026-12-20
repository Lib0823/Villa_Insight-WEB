package com.villainsight.zone.infra;

import com.villainsight.common.config.AppProperties;
import com.villainsight.trade.infra.PublicDataApiException;
import com.villainsight.zone.domain.ZoneLayer;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 브이월드 2D 데이터 API 2.0 (https://api.vworld.kr/req/data, request=GetFeature).
 * 한 번에 최대 1000건이라 영역(BOX)별로 페이지를 넘기며 받는다. 응답 result 는 GeoJSON FeatureCollection.
 * 용도지역지구 레이어(LT_C_UQ*, LT_C_UD801)는 uname, 도시계획 레이어(LT_C_UPISUQ*)는 dgm_nm 에 이름이 있다.
 */
@Slf4j
@Component
public class VworldZoneClient {

    private final AppProperties.Vworld config;
    private final JsonMapper mapper;
    private final RestClient restClient;

    public VworldZoneClient(AppProperties properties, JsonMapper mapper) {
        this.config = properties.vworld();
        this.mapper = mapper;
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean available() {
        return config.hasKey();
    }

    /** vworldId 레이어의 영역 안 구역 전부. 용도지역(LT_C_UQ111)은 이름으로 세부 레이어를 나눈다. */
    public List<ZoneFeature> fetch(String vworldId, double minLng, double minLat, double maxLng, double maxLat) {
        List<ZoneFeature> result = new ArrayList<>();
        int page = 1;
        while (true) {
            JsonNode response = request(vworldId, "BOX(%f,%f,%f,%f)".formatted(minLng, minLat, maxLng, maxLat), page);
            String status = response.path("status").asString();
            if ("NOT_FOUND".equals(status)) {
                return result;
            }
            if (!"OK".equals(status)) {
                throw new PublicDataApiException("브이월드 " + vworldId + " 오류: "
                        + response.path("error").path("text").asString(status));
            }
            for (JsonNode f : response.path("result").path("featureCollection").path("features")) {
                toFeature(vworldId, f).ifPresent(result::add);
            }
            int totalPages = Integer.parseInt(response.path("page").path("total").asString("1"));
            if (page >= totalPages) {
                return result;
            }
            page++;
        }
    }

    Optional<ZoneFeature> toFeature(String vworldId, JsonNode f) {
        JsonNode props = f.path("properties");
        String name = firstText(props, "uname", "dgm_nm");
        ZoneLayer layer;
        if ("LT_C_UQ111".equals(vworldId)) {
            if (name == null) {
                // 도시지역 전체 경계(uname 없음)는 세부 용도지역과 겹치므로 버린다.
                return Optional.empty();
            }
            layer = ZoneLayer.fromZoningName(name);
        } else {
            layer = ZoneLayer.planningLayers().stream().filter(l -> l.vworldId().equals(vworldId)).findFirst()
                    .orElseThrow();
            // LT_C_UQ162 에는 도시자연공원구역 말고 일반 공원·녹지·공공공지(도시계획시설)도 섞여 온다.
            // 이것들까지 "건축 크게 제한"으로 띄우면 거의 모든 동에 잘못된 경고가 붙어서 이름으로 거른다.
            if (layer == ZoneLayer.URBAN_NATURE_PARK && (name == null || !name.contains("도시자연공원"))) {
                return Optional.empty();
            }
        }
        String sourceId = f.path("id").isMissingNode() || f.path("id").isNull()
                ? Integer.toHexString(f.path("geometry").toString().hashCode())
                : f.path("id").asString();
        return Optional.of(new ZoneFeature(layer, vworldId + ":" + sourceId,
                name == null ? layer.label() : name, mapper.writeValueAsString(props),
                mapper.writeValueAsString(f.path("geometry"))));
    }

    private JsonNode request(String data, String geomFilter, int page) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("service", "data");
        params.put("version", "2.0");
        params.put("request", "GetFeature");
        params.put("format", "json");
        params.put("data", data);
        params.put("geomFilter", geomFilter);
        params.put("geometry", "true");
        params.put("attribute", "true");
        params.put("crs", "EPSG:4326");
        params.put("size", String.valueOf(config.pageSize()));
        params.put("page", String.valueOf(page));
        params.put("key", config.apiKey());
        params.put("domain", config.domain());
        String query = params.entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        String body = restClient.get().uri(URI.create(config.baseUrl() + "?" + query)).retrieve().body(String.class);
        return mapper.readTree(body).path("response");
    }

    private static String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode v = node.path(field);
            if (!v.isMissingNode() && !v.isNull() && !v.asString().isBlank()) {
                return v.asString().trim();
            }
        }
        return null;
    }
}
