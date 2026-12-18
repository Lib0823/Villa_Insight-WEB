package com.villainsight.rule.application;

import java.util.Map;
import java.util.Objects;
import tools.jackson.databind.JsonNode;

/**
 * 규정 조건식 평가기.
 * {} → 항상, {"field":x,"eq":v}, {"field":x,"in":[..]}, {"all":[..]}, {"any":[..]}, {"not":{..}}
 */
public final class ConditionEvaluator {

    private ConditionEvaluator() {
    }

    public static boolean matches(JsonNode condition, Map<String, Object> context) {
        if (condition == null || condition.isNull() || condition.isEmpty()) {
            return true;
        }
        if (condition.has("all")) {
            for (JsonNode c : condition.get("all")) {
                if (!matches(c, context)) {
                    return false;
                }
            }
            return true;
        }
        if (condition.has("any")) {
            for (JsonNode c : condition.get("any")) {
                if (matches(c, context)) {
                    return true;
                }
            }
            return false;
        }
        if (condition.has("not")) {
            return !matches(condition.get("not"), context);
        }
        if (!condition.has("field")) {
            throw new IllegalArgumentException("알 수 없는 조건식: " + condition);
        }
        Object actual = context.get(condition.get("field").asString());
        if (condition.has("eq")) {
            return equalsValue(condition.get("eq"), actual);
        }
        if (condition.has("in")) {
            for (JsonNode v : condition.get("in")) {
                if (equalsValue(v, actual)) {
                    return true;
                }
            }
            return false;
        }
        throw new IllegalArgumentException("eq 또는 in 이 필요합니다: " + condition);
    }

    private static boolean equalsValue(JsonNode expected, Object actual) {
        if (actual == null) {
            return expected.isNull();
        }
        if (expected.isBoolean()) {
            return actual instanceof Boolean b && b == expected.booleanValue();
        }
        if (expected.isNumber()) {
            return actual instanceof Number n && n.doubleValue() == expected.doubleValue();
        }
        return Objects.equals(expected.asString(), actual instanceof Enum<?> e ? e.name() : actual.toString());
    }
}
