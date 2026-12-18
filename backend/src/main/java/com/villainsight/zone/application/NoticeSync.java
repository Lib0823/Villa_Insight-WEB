package com.villainsight.zone.application;

import com.villainsight.ingest.IngestResult;
import com.villainsight.zone.domain.NoticeCategory;
import com.villainsight.zone.domain.NoticeText;
import com.villainsight.zone.source.NoticeDraft;
import com.villainsight.zone.source.NoticeSourceAdapter;
import java.sql.Array;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 고시·공고를 분류해 zone_notice 에 넣고, 내용으로 구역 정보를 고친다.
 * <ul>
 *   <li>토지거래허가 지정: 본문에 이름이 나온 구역에 허가구역 표시와 지정 만료일</li>
 *   <li>권리산정기준일: 이름이 나온 구역의 기준일</li>
 *   <li>신속통합기획: 이름이 나온 재개발 구역을 신속통합기획으로</li>
 * </ul>
 * 구역은 사업 코드(결정고시)로 먼저 잇고, 없으면 본문에 구역 이름이 그대로 나오는지로 잇는다.
 * 동은 "자치구 + 행정동" 이름이 함께 나올 때만 잇는다(동 이름만으로는 다른 구의 같은 이름과 섞인다).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeSync {

    /** 구역 이름이 이보다 짧으면("1구역" 등) 본문 매칭에서 뺀다. */
    static final int MIN_NAME_LENGTH = 4;

    private final JdbcTemplate jdbc;

    @Transactional
    public IngestResult sync(NoticeSourceAdapter adapter) {
        List<NoticeDraft> drafts = adapter.fetchRecent();
        List<ZoneRef> zones = jdbc.query("SELECT id, name, project_code FROM redevelopment_zone",
                (rs, i) -> new ZoneRef(rs.getLong(1), squash(rs.getString(2)), rs.getString(3)));
        List<RegionRef> regions = jdbc.query("SELECT adm_cd, sgg_nm, adm_nm FROM region",
                (rs, i) -> new RegionRef(rs.getString(1), squash(rs.getString(2)), squash(rs.getString(3))));
        int saved = 0;
        for (NoticeDraft d : drafts) {
            Set<Long> zoneIds = matchZones(d, zones);
            Optional<NoticeCategory> category = NoticeCategory.classify(d.title(), d.contents());
            if (category.isEmpty() && !zoneIds.isEmpty() && d.projectCode() != null && !d.projectCode().isBlank()) {
                // 정비구역 사업 코드로 이어진 결정고시는 제목에 키워드가 없어도 그 구역의 변경 고시다.
                category = Optional.of(NoticeCategory.ZONE_DESIGNATION);
            }
            if (category.isEmpty()) {
                continue;
            }
            String text = d.title() + " " + d.contents();
            Optional<LocalDate[]> period = category.get() == NoticeCategory.LAND_PERMIT
                    ? NoticeText.period(text) : Optional.empty();
            Optional<LocalDate> baseDate = NoticeText.rightsBaseDate(text);
            saved += save(adapter.source(), d, category.get(), period, baseDate, zoneIds, matchRegions(text, regions));
            apply(category.get(), period, baseDate, zoneIds);
        }
        int expired = jdbc.update("""
                UPDATE redevelopment_zone SET land_permit = FALSE
                WHERE land_permit AND land_permit_until IS NOT NULL AND land_permit_until < CURRENT_DATE
                """);
        log.info("고시 {} 훑음 {}건, 저장 {}건, 허가구역 만료 {}건", adapter.source(), drafts.size(), saved, expired);
        return IngestResult.of(drafts.size(), saved);
    }

    static Set<Long> matchZones(NoticeDraft d, List<ZoneRef> zones) {
        Set<Long> ids = new LinkedHashSet<>();
        String text = squash(d.title() + d.contents());
        for (ZoneRef z : zones) {
            boolean byCode = d.projectCode() != null && !d.projectCode().isBlank()
                    && d.projectCode().equals(z.projectCode());
            boolean byName = z.name().length() >= MIN_NAME_LENGTH && text.contains(z.name());
            if (byCode || byName) {
                ids.add(z.id());
            }
        }
        return ids;
    }

    static Set<String> matchRegions(String text, List<RegionRef> regions) {
        String t = squash(text);
        Set<String> codes = new LinkedHashSet<>();
        for (RegionRef r : regions) {
            if (t.contains(r.sggNm() + r.admNm()) || (t.contains(r.sggNm()) && t.contains(r.admNm())
                    && r.admNm().length() >= 3)) {
                codes.add(r.admCd());
            }
        }
        return codes;
    }

    private int save(String source, NoticeDraft d, NoticeCategory category, Optional<LocalDate[]> period,
            Optional<LocalDate> baseDate, Set<Long> zoneIds, Set<String> admCds) {
        return jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    INSERT INTO zone_notice (source, external_id, category, title, summary, organ, published_on,
                      effective_from, effective_until, base_date, url, project_code, zone_ids, adm_cds)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (source, external_id) DO UPDATE SET
                      category = EXCLUDED.category, title = EXCLUDED.title, summary = EXCLUDED.summary,
                      effective_from = EXCLUDED.effective_from, effective_until = EXCLUDED.effective_until,
                      base_date = EXCLUDED.base_date, url = EXCLUDED.url, zone_ids = EXCLUDED.zone_ids,
                      adm_cds = EXCLUDED.adm_cds
                    """);
            Array zoneArray = con.createArrayOf("bigint", zoneIds.toArray());
            Array admArray = con.createArrayOf("varchar", admCds.toArray());
            ps.setString(1, source);
            ps.setString(2, d.externalId());
            ps.setString(3, category.name());
            ps.setString(4, cut(d.title(), 300));
            ps.setString(5, cut(d.contents(), 1000));
            ps.setString(6, cut(d.organ(), 100));
            ps.setDate(7, Date.valueOf(d.publishedOn()));
            ps.setDate(8, period.map(p -> Date.valueOf(p[0])).orElse(null));
            ps.setDate(9, period.map(p -> Date.valueOf(p[1])).orElse(null));
            ps.setDate(10, baseDate.map(Date::valueOf).orElse(null));
            ps.setString(11, d.url());
            ps.setString(12, d.projectCode());
            ps.setArray(13, zoneArray);
            ps.setArray(14, admArray);
            return ps;
        });
    }

    private void apply(NoticeCategory category, Optional<LocalDate[]> period, Optional<LocalDate> baseDate,
            Set<Long> zoneIds) {
        if (zoneIds.isEmpty()) {
            return;
        }
        Long[] ids = zoneIds.toArray(new Long[0]);
        List<Object[]> args = new ArrayList<>();
        switch (category) {
            case LAND_PERMIT -> period.filter(p -> !p[1].isBefore(LocalDate.now())).ifPresent(p -> {
                for (Long id : ids) {
                    args.add(new Object[] {Date.valueOf(p[1]), Date.valueOf(p[1]), id});
                }
                jdbc.batchUpdate("""
                        UPDATE redevelopment_zone SET land_permit = TRUE,
                          land_permit_until = CASE WHEN land_permit_until IS NULL OR land_permit_until < ?
                            THEN ? ELSE land_permit_until END
                        WHERE id = ?
                        """, args);
            });
            case FAST_TRACK -> {
                for (Long id : ids) {
                    args.add(new Object[] {id});
                }
                jdbc.batchUpdate("UPDATE redevelopment_zone SET zone_type = '신속통합기획' "
                        + "WHERE id = ? AND zone_type = '재개발'", args);
            }
            default -> {
                // 지정·해제 고시는 구역 목록 동기화(RedevelopmentZoneSync)가 반영한다.
            }
        }
        baseDate.ifPresent(date -> {
            List<Object[]> dateArgs = new ArrayList<>();
            for (Long id : ids) {
                dateArgs.add(new Object[] {Date.valueOf(date), id});
            }
            jdbc.batchUpdate("UPDATE redevelopment_zone SET rights_base_date = ? WHERE id = ?", dateArgs);
        });
    }

    static String squash(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "");
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    record ZoneRef(long id, String name, String projectCode) {
    }

    record RegionRef(String admCd, String sggNm, String admNm) {
    }
}
