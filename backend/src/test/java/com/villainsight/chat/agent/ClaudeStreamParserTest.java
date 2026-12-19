package com.villainsight.chat.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ClaudeStreamParserTest {

    private final List<String> texts = new ArrayList<>();
    private final List<String> tools = new ArrayList<>();
    private final ClaudeStreamParser parser = new ClaudeStreamParser(JsonMapper.builder().build(), new ChatListener() {
        @Override
        public void onText(String delta) {
            texts.add(delta);
        }

        @Override
        public void onTool(String toolName) {
            tools.add(toolName);
        }
    });

    @Test
    void 글_조각과_도구_사용을_알리고_최종_답을_돌려준다() {
        parser.accept("{\"type\":\"system\",\"subtype\":\"init\",\"session_id\":\"s-1\"}");
        parser.accept("{\"type\":\"stream_event\",\"event\":{\"type\":\"content_block_start\",\"content_block\":"
                + "{\"type\":\"tool_use\",\"name\":\"mcp__villa__get_region\"}}}");
        parser.accept("{\"type\":\"stream_event\",\"event\":{\"type\":\"content_block_delta\",\"delta\":"
                + "{\"type\":\"text_delta\",\"text\":\"인헌동은 \"}}}");
        parser.accept("not json");
        parser.accept("{\"type\":\"result\",\"subtype\":\"success\",\"is_error\":false,\"result\":\"인헌동은 280위예요\","
                + "\"session_id\":\"s-1\"}");

        assertThat(texts).containsExactly("인헌동은 ");
        assertThat(tools).containsExactly("get_region");
        assertThat(parser.finished()).isTrue();
        assertThat(parser.error()).isNull();
        assertThat(parser.sessionId()).isEqualTo("s-1");
        assertThat(parser.text()).isEqualTo("인헌동은 280위예요");
    }

    @Test
    void 턴_한도에_걸리면_쉬운_말로_알린다() {
        parser.accept("{\"type\":\"result\",\"subtype\":\"error_max_turns\",\"is_error\":true,\"result\":\"\"}");
        assertThat(parser.error()).contains("질문을 조금 좁혀");
    }
}
