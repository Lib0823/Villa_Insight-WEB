package com.villainsight.chat.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.villainsight.chat.data.ServiceDataQuery;
import com.villainsight.listing.api.ListingController;
import com.villainsight.rule.api.RegulationController;
import com.villainsight.score.api.RegionController;
import com.villainsight.watch.api.WatchController;
import com.villainsight.zone.api.ZoneController;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class McpEndpointTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final VillaTools tools = new VillaTools(mapper, mock(RegionController.class), mock(ZoneController.class),
            mock(ListingController.class), mock(WatchController.class), mock(RegulationController.class),
            mock(ServiceDataQuery.class));
    private final McpEndpoint endpoint = new McpEndpoint(tools, mapper, 8080);

    @Test
    void 도구_목록은_모두_읽기_전용이다() {
        JsonNode list = endpoint.dispatch("tools/list", mapper.createObjectNode());
        assertThat(list.path("tools").size()).isEqualTo(tools.names().size());
        list.path("tools").forEach(t -> {
            assertThat(t.path("annotations").path("readOnlyHint").asBoolean()).isTrue();
            assertThat(t.path("inputSchema").path("type").asString()).isEqualTo("object");
        });
        assertThat(tools.names()).noneMatch(n -> n.startsWith("save") || n.startsWith("delete") || n.contains("ingest"));
    }

    @Test
    void 점수_설명서는_코드의_항목_정의에서_만든다() {
        JsonNode result = endpoint.dispatch("tools/call",
                mapper.readTree("{\"name\":\"get_score_guide\",\"arguments\":{}}"));
        String text = result.path("content").get(0).path("text").asString();
        assertThat(text).contains("공시가 배수").contains("-110").contains("토지거래허가구역");
    }

    @Test
    void 인자가_빠지면_오류_결과로_알린다() {
        JsonNode result = endpoint.dispatch("tools/call", mapper.readTree("{\"name\":\"get_region\",\"arguments\":{}}"));
        assertThat(result.path("isError").asBoolean()).isTrue();
    }

    @Test
    void 토큰이_맞고_루프백에서_직접_온_요청만_받는다() {
        MockHttpServletRequest ok = new MockHttpServletRequest();
        ok.setRemoteAddr("127.0.0.1");
        ok.addHeader("Authorization", "Bearer " + endpoint.token());
        assertThat(endpoint.allowed(ok)).isTrue();

        MockHttpServletRequest tunnel = new MockHttpServletRequest();
        tunnel.setRemoteAddr("127.0.0.1");
        tunnel.addHeader("Authorization", "Bearer " + endpoint.token());
        tunnel.addHeader("Cf-Connecting-IP", "1.2.3.4");
        assertThat(endpoint.allowed(tunnel)).isFalse();

        MockHttpServletRequest noToken = new MockHttpServletRequest();
        noToken.setRemoteAddr("127.0.0.1");
        assertThat(endpoint.allowed(noToken)).isFalse();
    }
}
