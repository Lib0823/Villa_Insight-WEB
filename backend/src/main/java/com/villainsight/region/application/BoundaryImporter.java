package com.villainsight.region.application;

import com.villainsight.common.config.AppProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 행정동 경계 GeoJSON(admdongkor)을 region 테이블에 넣는다.
 * 파일: https://github.com/vuski/admdongkor (scripts/download-boundaries.sh)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BoundaryImporter {

    private static final String UPSERT_SQL = """
            INSERT INTO region (adm_cd, sido_cd, sido_nm, sgg_cd, sgg_nm, adm_nm, full_nm, geom)
            VALUES (?, ?, ?, ?, ?, ?, ?, ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(?), 4326)))
            ON CONFLICT (adm_cd) DO UPDATE SET
              sido_nm = EXCLUDED.sido_nm, sgg_nm = EXCLUDED.sgg_nm, adm_nm = EXCLUDED.adm_nm,
              full_nm = EXCLUDED.full_nm, geom = EXCLUDED.geom, updated_at = now()
            """;

    private final AppProperties properties;
    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public boolean boundaryFileExists() {
        return Files.exists(Path.of(properties.boundary().geojsonPath()));
    }

    @Transactional
    public int importAll() {
        Path path = Path.of(properties.boundary().geojsonPath());
        if (!Files.exists(path)) {
            throw new IllegalStateException("행정동 경계 파일이 없습니다: " + path.toAbsolutePath()
                    + " (scripts/download-boundaries.sh 로 내려받으세요)");
        }
        JsonNode root;
        try {
            root = jsonMapper.readTree(Files.newInputStream(path));
        } catch (IOException e) {
            throw new IllegalStateException("경계 파일을 읽지 못했습니다: " + path, e);
        }
        List<Object[]> batch = new ArrayList<>();
        int count = 0;
        for (JsonNode feature : root.path("features")) {
            JsonNode p = feature.path("properties");
            String fullNm = p.path("adm_nm").asString();
            String admNm = fullNm.substring(fullNm.lastIndexOf(' ') + 1);
            batch.add(new Object[] {
                p.path("adm_cd2").asString(), p.path("sido").asString(), p.path("sidonm").asString(),
                p.path("sgg").asString(), p.path("sggnm").asString(), admNm, fullNm,
                feature.path("geometry").toString()
            });
            if (batch.size() == 300) {
                count += flush(batch);
            }
        }
        count += flush(batch);
        jdbcTemplate.update("""
                UPDATE region SET
                  center_lat = ST_Y(ST_PointOnSurface(geom)),
                  center_lng = ST_X(ST_PointOnSurface(geom)),
                  area_m2 = ST_Area(geom::geography)
                """);
        log.info("행정동 경계 {}건 적재", count);
        return count;
    }

    private int flush(List<Object[]> batch) {
        if (batch.isEmpty()) {
            return 0;
        }
        jdbcTemplate.batchUpdate(UPSERT_SQL, batch);
        int n = batch.size();
        batch.clear();
        return n;
    }
}
