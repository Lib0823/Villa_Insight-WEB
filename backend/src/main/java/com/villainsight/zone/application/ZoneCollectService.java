package com.villainsight.zone.application;

import com.villainsight.ingest.IngestResult;
import com.villainsight.zone.domain.ZoneLayer;
import com.villainsight.zone.infra.VworldZoneClient;
import com.villainsight.zone.infra.ZoneFeature;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 브이월드에서 규제·지정 구역을 받아 planning_zone 에 넣는다.
 * 시군구 경계 상자(BOX)마다 레이어별로 받는다. 상자가 겹쳐 같은 구역이 다시 와도 source_id 로 덮어쓴다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ZoneCollectService {

    private final VworldZoneClient client;
    private final ZoneWriter writer;
    private final JdbcTemplate jdbc;

    public boolean available() {
        return client.available();
    }

    public boolean hasData() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM planning_zone WHERE source = 'VWORLD'", Integer.class);
        return n != null && n > 0;
    }

    public IngestResult collect(List<String> sggCodes) {
        Set<String> vworldIds = new LinkedHashSet<>();
        ZoneLayer.planningLayers().forEach(l -> vworldIds.add(l.vworldId()));
        int received = 0;
        int affected = 0;
        List<String> failures = new ArrayList<>();
        for (String sgg : sggCodes) {
            double[] box = jdbc.queryForObject("""
                    SELECT ST_XMin(e), ST_YMin(e), ST_XMax(e), ST_YMax(e)
                    FROM (SELECT ST_Extent(geom)::geometry AS e FROM region WHERE sgg_cd = ?) t
                    """, (rs, i) -> rs.getObject(1) == null ? null
                    : new double[] {rs.getDouble(1), rs.getDouble(2), rs.getDouble(3), rs.getDouble(4)}, sgg);
            if (box == null) {
                continue;
            }
            for (String id : vworldIds) {
                try {
                    List<ZoneFeature> features = client.fetch(id, box[0], box[1], box[2], box[3]);
                    received += features.size();
                    affected += writer.upsert("VWORLD", features);
                } catch (RuntimeException e) {
                    failures.add(sgg + "/" + id);
                    log.warn("구역 수집 실패 {} {}: {}", sgg, id, e.getMessage());
                }
            }
        }
        if (failures.isEmpty()) {
            return IngestResult.of(received, affected);
        }
        log.warn("구역 수집 실패 {}건: {}", failures.size(), failures);
        return new IngestResult(received, affected, "실패 " + failures.size() + "건 (로그 확인)");
    }
}
