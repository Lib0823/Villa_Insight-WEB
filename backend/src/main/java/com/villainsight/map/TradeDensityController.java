package com.villainsight.map;

import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 지도 "거래 분포" 레이어. 일반 매물(호가)은 수집하지 않으므로, 대신 최근 빌라 매매·전월세 신고가 어디에 몰리는지를
 * 지번 좌표 점으로 보여 준다. 응답은 점 하나당 [위도, 경도, 매매 건수, 전월세 건수] 배열로 줄였다.
 */
@RestController
@RequestMapping("/api/map")
@RequiredArgsConstructor
public class TradeDensityController {

    private final JdbcTemplate jdbc;

    @Operation(summary = "최근 빌라 매매·전월세 신고 분포 (지번 좌표별 건수)")
    @GetMapping("/trade-density")
    public List<double[]> tradeDensity(@RequestParam(defaultValue = "6") int months,
                                       @RequestParam(defaultValue = "11") String sido) {
        int m = Math.max(1, Math.min(months, 24));
        return jdbc.query("""
                SELECT round(p.lat::numeric, 5) AS lat, round(p.lng::numeric, 5) AS lng,
                       count(*) FILTER (WHERE t.kind = 'VILLA_SALE') AS sale,
                       count(*) FILTER (WHERE t.kind = 'VILLA_RENT') AS rent
                FROM real_trade t
                JOIN parcel_point p USING (sgg_cd, umd_nm, jibun)
                WHERE p.found AND t.kind IN ('VILLA_SALE', 'VILLA_RENT') AND NOT t.cancelled
                  AND t.sgg_cd LIKE ? AND t.deal_date >= current_date - make_interval(months => ?)
                GROUP BY 1, 2
                """, (rs, i) -> new double[] {rs.getDouble(1), rs.getDouble(2), rs.getInt(3), rs.getInt(4)},
                sido + "%", m);
    }
}
