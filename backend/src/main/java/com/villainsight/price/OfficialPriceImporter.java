package com.villainsight.price;

import com.villainsight.common.config.AppProperties;
import com.villainsight.ingest.IngestResult;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 국토교통부 공동주택 공시가격 파일(공공데이터포털 파일데이터 "국토교통부_주택 공시가격 정보", 매년 10월 갱신)을
 * official_price 에 넣는다. 공시가격 API 는 브이월드에서만 나와서 파일로 대신한다.
 * zip 안의 가장 큰 csv 가 본 데이터다. 대상 시도 행만 넣는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OfficialPriceImporter {

    private static final int BATCH = 5_000;

    private final AppProperties properties;
    private final JdbcTemplate jdbc;

    public boolean fileExists() {
        String zip = properties.boundary().officialPriceZip();
        return zip != null && !zip.isBlank() && Files.isRegularFile(Path.of(zip));
    }

    /** 파일의 기준연도가 이미 들어 있으면 다시 넣지 않는다. */
    public boolean hasData() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM official_price", Integer.class);
        return n != null && n > 0;
    }

    public IngestResult importFile() {
        Set<String> sidoNames = sidoNames();
        Path path = Path.of(properties.boundary().officialPriceZip());
        int read = 0;
        int saved = 0;
        // 파일 이름이 CP949 로 들어 있다.
        try (ZipFile zip = new ZipFile(path.toFile(), java.nio.charset.Charset.forName("MS949"))) {
            ZipEntry data = zip.stream().filter(e -> e.getName().toLowerCase().endsWith(".csv"))
                    .max((a, b) -> Long.compare(a.getSize(), b.getSize()))
                    .orElseThrow(() -> new IllegalStateException("공시가격 zip 안에 csv 가 없습니다: " + path));
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(zip.getInputStream(data), StandardCharsets.UTF_8), 1 << 20)) {
                Map<String, Integer> col = header(reader.readLine());
                List<Object[]> batch = new ArrayList<>(BATCH);
                String line;
                while ((line = reader.readLine()) != null) {
                    read++;
                    String[] f = split(line);
                    if (f.length < col.size() || !sidoNames.contains(f[col.get("시도")])) {
                        continue;
                    }
                    Object[] row = toRow(f, col);
                    if (row != null) {
                        batch.add(row);
                    }
                    if (batch.size() >= BATCH) {
                        saved += insert(batch);
                        batch.clear();
                    }
                    if (read % 2_000_000 == 0) {
                        log.info("공시가격 파일 {}만 줄 읽음, {}건 반영", read / 10_000, saved);
                    }
                }
                saved += insert(batch);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("공시가격 파일을 읽지 못했습니다: " + path, e);
        }
        log.info("공시가격 적재: {}줄 중 {}건", read, saved);
        return IngestResult.of(read, saved);
    }

    private Set<String> sidoNames() {
        List<String> codes = properties.sample().sidoCodeList();
        return Set.copyOf(jdbc.queryForList("SELECT DISTINCT sido_nm FROM region WHERE sido_cd = ANY (?)", String.class,
                (Object) codes.toArray(String[]::new)));
    }

    static Map<String, Integer> header(String line) {
        if (line == null) {
            throw new IllegalStateException("공시가격 파일이 비어 있습니다");
        }
        String[] names = split(line.replace("\uFEFF", ""));
        Map<String, Integer> col = new HashMap<>();
        for (int i = 0; i < names.length; i++) {
            col.put(names[i].trim(), i);
        }
        for (String need : List.of("기준연도", "시도", "시군구", "동리", "법정동코드", "본번", "부번", "단지명", "동명",
                "호명", "전용면적", "공시가격")) {
            if (!col.containsKey(need)) {
                throw new IllegalStateException("공시가격 파일 열이 없습니다: " + need);
            }
        }
        return col;
    }

    /** 모든 열이 큰따옴표로 싸여 있고 값 안에 쉼표·따옴표가 없다(파일 설명). */
    static String[] split(String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
            return trimmed.split("\",\"", -1);
        }
        return trimmed.split(",", -1);
    }

    /** [base_year, sgg_cd, umd_nm, jibun, building_name, dong, ho, exclusive_area, price]. 실거래 지번 형식("본번-부번")에 맞춘다. */
    static Object[] toRow(String[] f, Map<String, Integer> col) {
        try {
            String code = f[col.get("법정동코드")];
            String umd = f[col.get("동리")].isBlank() ? f[col.get("읍면")] : f[col.get("동리")];
            int main = Integer.parseInt(f[col.get("본번")].trim());
            int sub = f[col.get("부번")].isBlank() ? 0 : Integer.parseInt(f[col.get("부번")].trim());
            long price = Long.parseLong(f[col.get("공시가격")].trim());
            if (code.length() < 5 || umd.isBlank() || price <= 0) {
                return null;
            }
            String jibun = main + (sub > 0 ? "-" + sub : "");
            return new Object[] {Integer.parseInt(f[col.get("기준연도")].trim()), code.substring(0, 5), umd.trim(), jibun,
                blankToNull(f[col.get("단지명")]), f[col.get("동명")].trim(), f[col.get("호명")].trim(),
                new BigDecimal(f[col.get("전용면적")].trim()), price};
        } catch (RuntimeException e) {
            return null;
        }
    }

    private int insert(List<Object[]> batch) {
        if (batch.isEmpty()) {
            return 0;
        }
        int[] done = jdbc.batchUpdate("""
                INSERT INTO official_price (base_year, sgg_cd, umd_nm, jibun, building_name, dong, ho, exclusive_area, price)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (base_year, sgg_cd, umd_nm, jibun, dong, ho) DO UPDATE SET price = EXCLUDED.price,
                  exclusive_area = EXCLUDED.exclusive_area, building_name = EXCLUDED.building_name
                """, batch);
        int n = 0;
        for (int d : done) {
            n += d == java.sql.Statement.SUCCESS_NO_INFO ? 1 : Math.max(d, 0);
        }
        return n;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
