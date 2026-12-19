package com.villainsight.population;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.villainsight.trade.infra.PublicDataApiException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class MoisPopulationCollectorTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void 껍데기_이름과_상관없이_item_을_꺼낸다() {
        var many = MoisPopulationCollector.parseItems(mapper, """
                {"Response":{"head":{"resultCode":"0"},"items":{"item":[{"admmCd":"1130551000"},{"admmCd":"1130552000"}]}}}
                """);
        assertThat(many).hasSize(2);
        var one = MoisPopulationCollector.parseItems(mapper, """
                {"response":{"body":{"items":{"item":{"admmCd":"1130551000"}}}}}
                """);
        assertThat(one).hasSize(1);
    }

    @Test
    void 미등록_키_오류는_예외() {
        assertThatThrownBy(() -> MoisPopulationCollector.parseItems(mapper, """
                {"OpenAPI_ServiceResponse":{"cmmMsgHeader":{"errMsg":"SERVICE_KEY_IS_NOT_REGISTERED_ERROR"}}}
                """)).isInstanceOf(PublicDataApiException.class).hasMessageContaining("NOT_REGISTERED");
    }
}
