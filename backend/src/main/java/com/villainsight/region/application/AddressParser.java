package com.villainsight.region.application;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 지번 주소("서울특별시 관악구 봉천동 123-4") → 시군구 코드, 법정동 이름, 지번.
 * 외부 지오코딩 없이 region 테이블의 시군구 이름으로 맞춘다.
 */
@Component
@RequiredArgsConstructor
public class AddressParser {

    private static final Pattern JIBUN = Pattern.compile("(산\\s?)?\\d+(-\\d+)?$");
    private static final Pattern UMD = Pattern.compile("^[가-힣0-9.]+(동|가|리|읍|면)$");

    private final JdbcTemplate jdbc;

    public record ParsedAddress(String sggCd, String sggNm, String umdNm, String jibun) {
    }

    public Optional<ParsedAddress> parse(String address) {
        if (address == null || address.isBlank()) {
            return Optional.empty();
        }
        String[] tokens = address.trim().replaceAll("\\s+", " ").split(" ");
        List<String[]> sggs = jdbc.query("SELECT DISTINCT sgg_cd, sido_nm, sgg_nm FROM region",
                (rs, i) -> new String[] {rs.getString(1), rs.getString(2), rs.getString(3)});
        String normalized = String.join(" ", tokens);
        String[] best = null;
        for (String[] s : sggs) {
            boolean sggMatch = normalized.contains(s[2]);
            boolean sidoMatch = normalized.contains(s[1]) || normalized.contains(s[1].substring(0, 2));
            if (sggMatch && sidoMatch && (best == null || s[2].length() > best[2].length())) {
                best = s;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        String umd = null;
        String jibun = null;
        for (String t : tokens) {
            if (umd == null && UMD.matcher(t).matches() && !best[2].endsWith(t) && !best[1].equals(t)) {
                umd = t;
            } else if (umd != null && jibun == null) {
                Matcher m = JIBUN.matcher(t);
                if (m.find()) {
                    jibun = m.group();
                }
            }
        }
        return Optional.of(new ParsedAddress(best[0], best[2], umd, jibun));
    }
}
