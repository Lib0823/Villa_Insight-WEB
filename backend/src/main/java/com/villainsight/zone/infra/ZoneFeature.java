package com.villainsight.zone.infra;

import com.villainsight.zone.domain.ZoneLayer;

/** 외부에서 받은 구역 한 건. geometryJson 은 GeoJSON geometry(EPSG:4326). */
public record ZoneFeature(ZoneLayer layer, String sourceId, String name, String attrsJson, String geometryJson) {
}
