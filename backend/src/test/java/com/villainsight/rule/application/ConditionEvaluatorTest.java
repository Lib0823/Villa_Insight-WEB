package com.villainsight.rule.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ConditionEvaluatorTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private enum Holding { NONE, OFFICETEL_1 }

    private static JsonNode json(String s) {
        return MAPPER.readTree(s);
    }

    @Test
    void emptyConditionAlwaysMatches() {
        assertThat(ConditionEvaluator.matches(json("{}"), Map.of())).isTrue();
        assertThat(ConditionEvaluator.matches(null, Map.of())).isTrue();
    }

    @Test
    void eqComparesEnumsByName() {
        var ctx = Map.<String, Object>of("houseHolding", Holding.OFFICETEL_1);

        assertThat(ConditionEvaluator.matches(json("{\"field\":\"houseHolding\",\"eq\":\"OFFICETEL_1\"}"), ctx)).isTrue();
        assertThat(ConditionEvaluator.matches(json("{\"field\":\"houseHolding\",\"eq\":\"NONE\"}"), ctx)).isFalse();
    }

    @Test
    void combinesAllAnyNotAndIn() {
        var ctx = Map.<String, Object>of("adjusted", true, "houses", 2, "plan", "KEEP");
        var condition = json("""
                {"all":[
                  {"field":"adjusted","eq":true},
                  {"any":[{"field":"houses","eq":3},{"field":"plan","in":["KEEP","SELL_LATER"]}]},
                  {"not":{"field":"houses","eq":1}}
                ]}""");

        assertThat(ConditionEvaluator.matches(condition, ctx)).isTrue();
    }

    @Test
    void missingFieldOnlyMatchesNull() {
        assertThat(ConditionEvaluator.matches(json("{\"field\":\"x\",\"eq\":\"A\"}"), Map.of())).isFalse();
        assertThat(ConditionEvaluator.matches(json("{\"field\":\"x\",\"eq\":null}"), Map.of())).isTrue();
    }

    @Test
    void rejectsUnknownOperator() {
        assertThatThrownBy(() -> ConditionEvaluator.matches(json("{\"field\":\"x\",\"gt\":1}"), Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
