package com.villainsight.geo;

import com.villainsight.ingest.IngestResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 실거래·매물의 지번을 좌표로 바꿔 행정동을 정확히 정한다. 법정동 이름만으로는 행정동을 못 고르는 경우
 * (예: 법정동 봉천동 → 행정동 청룡동·보라매동 등)를 푼다. 한 번 찾은 지번은 parcel_point 에 남겨 다시 묻지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ParcelLocationService {

    /** 카카오 로컬 API 하루 한도 안에서 한 번에 묻는 최대 지번 수. 남은 건 다음 수집 때 이어서 한다. */
    static final int MAX_LOOKUPS = 60_000;
    private static final int PARALLEL = 8;
    private static final int CHUNK = 1_000;

    private final KakaoGeocoder geocoder;
    private final JdbcTemplate jdbc;

    public boolean available() {
        return geocoder.available();
    }

    record Parcel(String sggCd, String umdNm, String jibun, String address) {
    }

    public IngestResult locateAll() {
        List<Parcel> pending = jdbc.query("""
                SELECT q.sgg_cd, q.umd_nm, q.jibun, r.sido_nm || ' ' || r.sgg_nm || ' ' || q.umd_nm || ' ' || q.jibun
                FROM (
                  SELECT DISTINCT sgg_cd, umd_nm, jibun FROM real_trade WHERE jibun IS NOT NULL AND jibun ~ '^(산 ?)?[0-9]'
                  UNION
                  SELECT DISTINCT sgg_cd, umd_nm, jibun FROM listing
                  WHERE sgg_cd IS NOT NULL AND umd_nm IS NOT NULL AND jibun ~ '^(산 ?)?[0-9]'
                ) q
                JOIN (SELECT DISTINCT sgg_cd, sido_nm, sgg_nm FROM region) r ON r.sgg_cd = q.sgg_cd
                WHERE NOT EXISTS (SELECT 1 FROM parcel_point p
                                  WHERE p.sgg_cd = q.sgg_cd AND p.umd_nm = q.umd_nm AND p.jibun = q.jibun)
                LIMIT ?
                """, (rs, i) -> new Parcel(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                MAX_LOOKUPS);
        int found = 0;
        for (int from = 0; from < pending.size(); from += CHUNK) {
            found += lookup(pending.subList(from, Math.min(pending.size(), from + CHUNK)));
            log.info("지번 좌표 변환 {}/{}건", Math.min(pending.size(), from + CHUNK), pending.size());
        }
        int trades = jdbc.update("""
                UPDATE real_trade t SET adm_cd = p.adm_cd
                FROM parcel_point p
                WHERE p.sgg_cd = t.sgg_cd AND p.umd_nm = t.umd_nm AND p.jibun = t.jibun
                  AND p.adm_cd IS NOT NULL AND t.adm_cd IS DISTINCT FROM p.adm_cd
                """);
        int listings = jdbc.update("""
                UPDATE listing l SET adm_cd = p.adm_cd, lat = p.lat, lng = p.lng
                FROM parcel_point p
                WHERE p.sgg_cd = l.sgg_cd AND p.umd_nm = l.umd_nm AND p.jibun = l.jibun AND p.adm_cd IS NOT NULL
                  AND (l.adm_cd IS DISTINCT FROM p.adm_cd OR l.lat IS DISTINCT FROM p.lat)
                """);
        log.info("지번 좌표: 새로 물은 {}건 중 {}건 찾음, 실거래 {}건·매물 {}건 행정동 갱신", pending.size(), found, trades, listings);
        return new IngestResult(pending.size(), trades + listings, "좌표 찾음 " + found + "건");
    }

    private int lookup(List<Parcel> parcels) {
        Semaphore gate = new Semaphore(PARALLEL);
        List<Future<Optional<KakaoGeocoder.Point>>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Parcel p : parcels) {
                futures.add(pool.submit(() -> {
                    gate.acquire();
                    try {
                        return geocoder.locate(p.address());
                    } finally {
                        gate.release();
                    }
                }));
            }
            List<Object[]> rows = new ArrayList<>();
            int found = 0;
            for (int i = 0; i < parcels.size(); i++) {
                Parcel p = parcels.get(i);
                Optional<KakaoGeocoder.Point> point = futures.get(i).get();
                if (point.isPresent()) {
                    found++;
                }
                Double lat = point.map(KakaoGeocoder.Point::lat).orElse(null);
                Double lng = point.map(KakaoGeocoder.Point::lng).orElse(null);
                rows.add(new Object[] {p.sggCd(), p.umdNm(), p.jibun(), point.isPresent(), lat, lng, lng, lat});
            }
            jdbc.batchUpdate("""
                    INSERT INTO parcel_point (sgg_cd, umd_nm, jibun, found, lat, lng, adm_cd)
                    SELECT ?, ?, ?, ?, ?, ?, (SELECT r.adm_cd FROM region r
                      WHERE ST_Contains(r.geom, ST_SetSRID(ST_MakePoint(?, ?), 4326)) LIMIT 1)
                    ON CONFLICT DO NOTHING
                    """, rows);
            return found;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("지번 좌표 변환이 중단되었습니다", e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw e.getCause() instanceof RuntimeException re ? re : new IllegalStateException(e.getCause());
        }
    }
}
