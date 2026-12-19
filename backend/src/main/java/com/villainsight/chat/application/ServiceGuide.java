package com.villainsight.chat.application;

import com.villainsight.score.domain.Metric;
import com.villainsight.score.domain.MetricGroup;
import com.villainsight.score.domain.Penalty;
import com.villainsight.zone.domain.NoticeCategory;
import com.villainsight.zone.domain.ZoneGroup;
import com.villainsight.zone.domain.ZoneLayer;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * 채팅이 알아야 할 서비스 지식. 점수 항목·감점·구역 레이어 설명을 코드의 enum 에서 바로 만들어
 * 화면과 채팅의 설명이 어긋나지 않게 한다.
 */
public final class ServiceGuide {

    private ServiceGuide() {
    }

    public static String scoring() {
        String metrics = Arrays.stream(Metric.values())
                .map(m -> "- [%s] %s: %s (%s)".formatted(m.group().label(), m.label(), m.formula(),
                        m.higherIsBetter() ? "높을수록 좋음" : "낮을수록 좋음"))
                .collect(Collectors.joining("\n"));
        String groups = Arrays.stream(MetricGroup.values()).map(MetricGroup::label).collect(Collectors.joining(", "));
        return """
                ## 동 추천 점수
                - 행정동마다 11개 항목을 같은 시·도 안 백분위(0~100)로 바꿔 더한다. 가중치는 없다. 만점 1,100점.
                - 4그룹(%s): 가격·임대 수요·입지는 각 300점, 공급·환금성은 200점.
                - 실거래 기반 항목은 12개월 표본이 %d건 미만이면 '표본 부족'으로 점수에서 빠진다.
                - 감점: %s(-%.0f점), %s(-%.0f점)
                %s
                """.formatted(groups, Metric.MIN_SAMPLE, Penalty.REDEVELOPMENT.label(), Penalty.REDEVELOPMENT.points(),
                Penalty.ALREADY_RISEN.label(), Penalty.ALREADY_RISEN.points(), metrics);
    }

    public static String zones() {
        String layers = Arrays.stream(ZoneGroup.values()).map(g -> "- %s: %s\n%s".formatted(g.label(), g.meaning(),
                Arrays.stream(ZoneLayer.values()).filter(l -> l.group() == g)
                        .map(l -> "  - %s: %s".formatted(l.label(), l.meaning())).collect(Collectors.joining("\n"))))
                .collect(Collectors.joining("\n"));
        String notices = Arrays.stream(NoticeCategory.values()).map(NoticeCategory::label)
                .collect(Collectors.joining(", "));
        return """
                ## 지도 구역 레이어
                %s
                ## 고시·공고 종류
                %s. 토지거래허가는 지정기간, 권리산정기준일은 그 날짜를 구역에 반영한다.
                정비구역 경계가 '위치 근사'이면 공개 데이터에 경계가 없어 대표 지번에 면적만큼 원으로 그린 것이다.
                """.formatted(layers, notices);
    }
}
