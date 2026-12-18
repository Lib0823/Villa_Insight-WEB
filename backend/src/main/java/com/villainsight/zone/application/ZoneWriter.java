package com.villainsight.zone.application;

import com.villainsight.zone.infra.ZoneFeature;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** planning_zone 적재. (layer, source_id) 로 덮어쓴다. */
@Component
@RequiredArgsConstructor
public class ZoneWriter {

    private final JdbcTemplate jdbc;

    public int upsert(String source, List<ZoneFeature> features) {
        if (features.isEmpty()) {
            return 0;
        }
        int[][] counts = jdbc.batchUpdate("""
                INSERT INTO planning_zone (layer, name, source, source_id, attrs, geom, updated_at)
                VALUES (?, ?, ?, ?, ?::jsonb, ST_Multi(ST_CollectionExtract(ST_MakeValid(
                  ST_SetSRID(ST_GeomFromGeoJSON(?), 4326)), 3)), now())
                ON CONFLICT (layer, source_id) DO UPDATE SET
                  name = EXCLUDED.name, attrs = EXCLUDED.attrs, geom = EXCLUDED.geom, updated_at = now()
                """, features, 500, (ps, f) -> {
                    ps.setString(1, f.layer().name());
                    ps.setString(2, f.name());
                    ps.setString(3, source);
                    ps.setString(4, f.sourceId());
                    ps.setString(5, f.attrsJson());
                    ps.setString(6, f.geometryJson());
                });
        int total = 0;
        for (int[] batch : counts) {
            for (int c : batch) {
                total += Math.max(c, 0);
            }
        }
        return total;
    }
}
