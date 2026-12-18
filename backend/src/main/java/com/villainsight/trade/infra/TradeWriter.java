package com.villainsight.trade.infra;

import com.villainsight.trade.domain.TradeRecord;
import java.sql.Date;
import java.util.List;
import java.util.function.BiFunction;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 실거래 upsert. 중복키가 같으면 해제 여부·등기일·행정동만 갱신한다(해제 신고 반영).
 */
@Component
@RequiredArgsConstructor
public class TradeWriter {

    private static final String UPSERT_SQL = """
            INSERT INTO real_trade (kind, dedup_key, sgg_cd, umd_nm, adm_cd, jibun, building_name, house_type,
              build_year, exclusive_area, land_area, floor, deal_date, price, deposit, monthly_rent,
              contract_type, dealing_type, cancelled, cancel_date, registered_date)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (kind, dedup_key) DO UPDATE SET
              cancelled = EXCLUDED.cancelled,
              cancel_date = EXCLUDED.cancel_date,
              registered_date = COALESCE(EXCLUDED.registered_date, real_trade.registered_date),
              adm_cd = COALESCE(EXCLUDED.adm_cd, real_trade.adm_cd),
              updated_at = now()
            WHERE real_trade.cancelled IS DISTINCT FROM EXCLUDED.cancelled
               OR real_trade.registered_date IS DISTINCT FROM COALESCE(EXCLUDED.registered_date, real_trade.registered_date)
               OR real_trade.adm_cd IS DISTINCT FROM COALESCE(EXCLUDED.adm_cd, real_trade.adm_cd)
            """;

    private final JdbcTemplate jdbcTemplate;

    /**
     * @param admResolver (시군구, 법정동) → 행정동 코드(없으면 null)
     * @return 새로 들어왔거나 바뀐 행 수
     */
    public int upsert(List<TradeRecord> records, BiFunction<String, String, String> admResolver) {
        if (records.isEmpty()) {
            return 0;
        }
        int[][] counts = jdbcTemplate.batchUpdate(UPSERT_SQL, records, 500, (ps, r) -> {
            ps.setString(1, r.kind().name());
            ps.setString(2, r.dedupKey());
            ps.setString(3, r.sggCd());
            ps.setString(4, r.umdNm());
            ps.setString(5, admResolver.apply(r.sggCd(), r.umdNm()));
            ps.setString(6, r.jibun());
            ps.setString(7, r.buildingName());
            ps.setString(8, r.houseType());
            ps.setObject(9, r.buildYear());
            ps.setBigDecimal(10, r.exclusiveArea());
            ps.setBigDecimal(11, r.landArea());
            ps.setObject(12, r.floor());
            ps.setDate(13, Date.valueOf(r.dealDate()));
            ps.setObject(14, r.price());
            ps.setObject(15, r.deposit());
            ps.setObject(16, r.monthlyRent());
            ps.setString(17, r.contractType());
            ps.setString(18, r.dealingType());
            ps.setBoolean(19, r.cancelled());
            ps.setDate(20, r.cancelDate() == null ? null : Date.valueOf(r.cancelDate()));
            ps.setDate(21, r.registeredDate() == null ? null : Date.valueOf(r.registeredDate()));
        });
        int affected = 0;
        for (int[] batch : counts) {
            for (int c : batch) {
                affected += Math.max(c, 0);
            }
        }
        return affected;
    }
}
