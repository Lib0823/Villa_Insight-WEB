package com.villainsight.zone.application;

import com.villainsight.zone.api.ZoneDtos.NoticeView;
import com.villainsight.zone.domain.NoticeCategory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** 고시·공고 조회: 최근 목록, 한 행정동에 걸리는 것. */
@Service
@RequiredArgsConstructor
public class ZoneNoticeQuery {

    private static final String SELECT = """
            SELECT n.id, n.category, n.title, n.summary, n.organ, n.published_on, n.effective_from,
              n.effective_until, n.base_date, n.url, n.source,
              ARRAY(SELECT z.name FROM redevelopment_zone z WHERE z.id = ANY(n.zone_ids) ORDER BY z.name) AS zone_names
            FROM zone_notice n
            """;

    private final JdbcTemplate jdbc;

    public List<NoticeView> recent(int limit) {
        return jdbc.query(SELECT + " ORDER BY n.published_on DESC, n.id DESC LIMIT ?", this::map,
                Math.max(1, Math.min(limit, 100)));
    }

    /** 이 동과 겹치는 정비구역에 이어진 고시와, 본문에 이 동 이름이 나온 고시. */
    public List<NoticeView> forRegion(String admCd, int limit) {
        return jdbc.query(SELECT + """
                WHERE ? = ANY(n.adm_cds) OR n.zone_ids && ARRAY(
                  SELECT z.id FROM redevelopment_zone z, region r
                  WHERE r.adm_cd = ? AND z.geom && r.geom AND ST_Intersects(z.geom, r.geom))
                ORDER BY n.published_on DESC, n.id DESC LIMIT ?
                """, this::map, admCd, admCd, Math.max(1, Math.min(limit, 50)));
    }

    private NoticeView map(ResultSet rs, int i) throws SQLException {
        NoticeCategory c = NoticeCategory.valueOf(rs.getString("category"));
        Object[] names = (Object[]) rs.getArray("zone_names").getArray();
        return new NoticeView(rs.getLong("id"), c.name(), c.label(), rs.getString("title"), rs.getString("summary"),
                rs.getString("organ"), rs.getString("published_on"), rs.getString("effective_from"),
                rs.getString("effective_until"), rs.getString("base_date"), rs.getString("url"),
                rs.getString("source"), Arrays.stream(names).map(String::valueOf).toList());
    }
}
