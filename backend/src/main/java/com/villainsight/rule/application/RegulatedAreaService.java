package com.villainsight.rule.application;

import com.villainsight.rule.domain.RegulatedArea;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** 시군구 코드 → 조정대상지역·토지거래허가 여부. */
@Service
@RequiredArgsConstructor
public class RegulatedAreaService {

    private final JdbcTemplate jdbc;

    public RegulatedArea of(String sggCd) {
        if (sggCd == null) {
            return RegulatedArea.none(null);
        }
        List<RegulatedArea> rows = jdbc.query("""
                SELECT ra.sgg_cd, coalesce(ra.sgg_nm, r.sgg_nm) AS sgg_nm, ra.adjusted, ra.overheated, ra.land_permit
                FROM regulated_area ra LEFT JOIN (SELECT DISTINCT sgg_cd, sgg_nm FROM region) r ON r.sgg_cd = ra.sgg_cd
                WHERE ra.sgg_cd = ?
                """, (rs, i) -> new RegulatedArea(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getBoolean(4),
                rs.getBoolean(5)), sggCd);
        if (!rows.isEmpty()) {
            return rows.getFirst();
        }
        List<String> names = jdbc.queryForList("SELECT sgg_nm FROM region WHERE sgg_cd = ? LIMIT 1", String.class, sggCd);
        return new RegulatedArea(sggCd, names.isEmpty() ? null : names.getFirst(), false, false, false);
    }
}
