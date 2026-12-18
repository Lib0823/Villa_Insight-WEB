package com.villainsight.zone.application;

import com.villainsight.ingest.IngestResult;
import com.villainsight.zone.infra.VworldGeocoder;
import com.villainsight.zone.source.ZoneDraft;
import com.villainsight.zone.source.ZoneSourceAdapter;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 정비구역 출처를 redevelopment_zone 에 맞춘다. 경계가 없는 출처는 대표 지번 좌표에 면적만 한 원을 그리고
 * approx_geom 으로 표시한다. 위치가 그대로인 구역은 좌표 변환을 다시 하지 않는다.
 * 이번에 안 온 구역(해제·폐지)은 지운다. 고시로 정한 권리산정기준일·토지거래허가·단계는 덮어쓰지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedevelopmentZoneSync {

    /** 면적을 모를 때 원 반지름(m). 서울 재개발 구역 중위 면적(약 7만㎡)의 원 반지름 수준. */
    static final double DEFAULT_RADIUS_M = 150;
    static final double MIN_RADIUS_M = 50;
    static final double MAX_RADIUS_M = 700;

    private final VworldGeocoder geocoder;
    private final JdbcTemplate jdbc;

    @Transactional
    public IngestResult sync(ZoneSourceAdapter adapter) {
        OffsetDateTime started = OffsetDateTime.now();
        List<ZoneDraft> drafts = adapter.fetch();
        Map<String, String> knownLocations = new HashMap<>();
        jdbc.query("SELECT source_id, location FROM redevelopment_zone WHERE source = ?",
                rs -> {
                    knownLocations.put(rs.getString(1), rs.getString(2));
                }, adapter.source());
        int saved = 0;
        int unlocated = 0;
        for (ZoneDraft d : drafts) {
            boolean sameSpot = knownLocations.containsKey(d.sourceId())
                    && d.geometryJson() == null && d.location().equals(knownLocations.get(d.sourceId()));
            if (sameSpot) {
                saved += touch(adapter.source(), d);
                continue;
            }
            Optional<String> geom = geometry(d);
            if (geom.isEmpty()) {
                unlocated++;
                continue;
            }
            saved += upsert(adapter.source(), d, geom.get());
        }
        int removed = jdbc.update("DELETE FROM redevelopment_zone WHERE source = ? AND updated_at < ?",
                adapter.source(), started);
        log.info("정비구역 {} 받음 {}건, 반영 {}건, 위치 못 찾음 {}건, 해제 {}건", adapter.source(), drafts.size(), saved,
                unlocated, removed);
        String note = unlocated > 0 ? "위치 못 찾음 " + unlocated + "건" : null;
        return new IngestResult(drafts.size(), saved + removed, note);
    }

    /** 경계 GeoJSON 이 있으면 그대로, 없으면 지번 좌표에 면적만큼의 원(SQL 에서 만든다)을 쓴다. */
    private Optional<String> geometry(ZoneDraft d) {
        if (d.geometryJson() != null) {
            return Optional.of("ST_Multi(ST_CollectionExtract(ST_MakeValid(ST_SetSRID(ST_GeomFromGeoJSON('"
                    + d.geometryJson().replace("'", "''") + "'), 4326)), 3))");
        }
        return geocoder.locate(d.location()).map(p -> String.format(Locale.ROOT,
                "ST_Multi(ST_Buffer(ST_SetSRID(ST_MakePoint(%.7f, %.7f), 4326)::geography, %.1f, 'quad_segs=8')::geometry)",
                p[0], p[1], radius(d.areaM2())));
    }

    static double radius(Double areaM2) {
        if (areaM2 == null || areaM2 <= 0) {
            return DEFAULT_RADIUS_M;
        }
        return Math.max(MIN_RADIUS_M, Math.min(MAX_RADIUS_M, Math.sqrt(areaM2 / Math.PI)));
    }

    private int upsert(String source, ZoneDraft d, String geomSql) {
        return jdbc.update("""
                INSERT INTO redevelopment_zone (name, zone_type, stage, geom, source, source_id, project_code,
                  location, area_m2, approx_geom, updated_at)
                VALUES (?, ?, ?, %s, ?, ?, ?, ?, ?, ?, now())
                ON CONFLICT (source, source_id) WHERE source_id IS NOT NULL DO UPDATE SET
                  name = EXCLUDED.name,
                  zone_type = CASE WHEN redevelopment_zone.zone_type = '신속통합기획'
                    THEN redevelopment_zone.zone_type ELSE EXCLUDED.zone_type END,
                  geom = EXCLUDED.geom, project_code = EXCLUDED.project_code, location = EXCLUDED.location,
                  area_m2 = EXCLUDED.area_m2, approx_geom = EXCLUDED.approx_geom, updated_at = now()
                """.formatted(geomSql), d.name(), d.zoneType(), d.stage(), source, d.sourceId(), d.projectCode(),
                d.location(), d.areaM2(), d.geometryJson() == null);
    }

    private int touch(String source, ZoneDraft d) {
        return jdbc.update("""
                UPDATE redevelopment_zone SET name = ?, project_code = ?, area_m2 = ?, updated_at = now(),
                  zone_type = CASE WHEN zone_type = '신속통합기획' THEN zone_type ELSE ? END
                WHERE source = ? AND source_id = ?
                """, d.name(), d.projectCode(), d.areaM2(), d.zoneType(), source, d.sourceId());
    }
}
