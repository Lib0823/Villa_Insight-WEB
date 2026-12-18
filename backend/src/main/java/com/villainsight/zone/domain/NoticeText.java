package com.villainsight.zone.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 고시·공고 본문에서 날짜와 기간을 뽑는다. 형식이 제각각이라 놓친 값은 비워 둔다. */
public final class NoticeText {

    /** 2026.8.31 / 2026. 8. 31. / 2026-08-31 / 2026년 8월 31일 */
    private static final Pattern DATE = Pattern.compile(
            "(20\\d{2})\\s*[.\\-년/]\\s*(\\d{1,2})\\s*[.\\-월/]\\s*(\\d{1,2})\\s*일?");
    private static final Pattern PERIOD = Pattern.compile(DATE.pattern() + "[^0-9]{0,12}?[~∼-]\\s*" + DATE.pattern());
    private static final Pattern BASE_DATE = Pattern.compile("권리산정\\s*기준일[^0-9]{0,20}" + DATE.pattern());

    private NoticeText() {
    }

    /** 첫 번째 "날짜 ~ 날짜" 기간. 토지거래허가 지정기간에 쓴다. */
    public static Optional<LocalDate[]> period(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher m = PERIOD.matcher(text);
        while (m.find()) {
            LocalDate from = date(m.group(1), m.group(2), m.group(3));
            LocalDate to = date(m.group(4), m.group(5), m.group(6));
            if (from != null && to != null && !to.isBefore(from)) {
                return Optional.of(new LocalDate[] {from, to});
            }
        }
        return Optional.empty();
    }

    /** "권리산정기준일 ... 날짜" 의 날짜. */
    public static Optional<LocalDate> rightsBaseDate(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher m = BASE_DATE.matcher(text);
        return m.find() ? Optional.ofNullable(date(m.group(1), m.group(2), m.group(3))) : Optional.empty();
    }

    /** "○○구역", "○○ 모아타운" 같은 구역 이름 후보. 본문에서 고시 대상 구역과 이름을 맞출 때 쓴다. */
    public static List<String> zoneNames(String text) {
        List<String> names = new ArrayList<>();
        if (text == null) {
            return names;
        }
        Matcher m = Pattern.compile("([가-힣0-9]{2,15}(?:구역|지구|모아타운))").matcher(text);
        while (m.find()) {
            String n = m.group(1);
            if (!names.contains(n) && !n.startsWith("허가구역") && !n.startsWith("정비구역")) {
                names.add(n);
            }
        }
        return names;
    }

    private static LocalDate date(String y, String m, String d) {
        try {
            return LocalDate.of(Integer.parseInt(y), Integer.parseInt(m), Integer.parseInt(d));
        } catch (java.time.DateTimeException | NumberFormatException e) {
            return null;
        }
    }
}
