package com.villainsight.chat.agent;

import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Claude Code `--output-format stream-json --verbose --include-partial-messages` 출력 한 줄씩 해석한다.
 * <ul>
 *   <li>system/init: 대화 id</li>
 *   <li>stream_event: 글 조각(text_delta), 도구 시작(content_block_start 의 tool_use)</li>
 *   <li>result: 최종 답, 성공 여부</li>
 * </ul>
 * 모르는 줄은 무시한다(Claude Code 버전마다 줄 종류가 늘어난다).
 */
public final class ClaudeStreamParser {

    /** MCP 도구 이름 앞부분 "mcp__서버__" 를 떼어 화면에 보인다. */
    private static final String MCP_PREFIX = "mcp__";

    private final JsonMapper mapper;
    private final ChatListener listener;
    private final StringBuilder streamed = new StringBuilder();
    private final List<String> tools = new ArrayList<>();
    private String sessionId;
    private String resultText;
    private String error;
    private boolean finished;

    public ClaudeStreamParser(JsonMapper mapper, ChatListener listener) {
        this.mapper = mapper;
        this.listener = listener;
    }

    public void accept(String line) {
        if (line == null || line.isBlank() || line.charAt(0) != '{') {
            return;
        }
        JsonNode n;
        try {
            n = mapper.readTree(line);
        } catch (RuntimeException e) {
            return;
        }
        if (!n.path("session_id").asString("").isEmpty()) {
            sessionId = n.path("session_id").asString();
        }
        switch (n.path("type").asString("")) {
            case "stream_event" -> streamEvent(n.path("event"));
            case "result" -> result(n);
            default -> {
                // system, assistant, user 등: 글은 stream_event 로 이미 받았다.
            }
        }
    }

    private void streamEvent(JsonNode e) {
        String type = e.path("type").asString("");
        if ("content_block_delta".equals(type) && "text_delta".equals(e.path("delta").path("type").asString(""))) {
            String text = e.path("delta").path("text").asString("");
            if (!text.isEmpty()) {
                streamed.append(text);
                listener.onText(text);
            }
        } else if ("content_block_start".equals(type)
                && "tool_use".equals(e.path("content_block").path("type").asString(""))) {
            String name = shortName(e.path("content_block").path("name").asString(""));
            tools.add(name);
            listener.onTool(name);
        }
    }

    private void result(JsonNode n) {
        finished = true;
        resultText = n.path("result").asString("");
        boolean failed = n.path("is_error").asBoolean(false) || !"success".equals(n.path("subtype").asString(""));
        if (failed) {
            error = switch (n.path("subtype").asString("")) {
                case "error_max_turns" -> "데이터를 너무 여러 번 찾느라 답을 끝내지 못했어요. 질문을 조금 좁혀 주세요.";
                default -> resultText.isBlank() ? "Claude Code 가 답을 만들지 못했어요." : resultText;
            };
        }
    }

    static String shortName(String toolName) {
        if (toolName.startsWith(MCP_PREFIX)) {
            int i = toolName.indexOf("__", MCP_PREFIX.length());
            return i < 0 ? toolName : toolName.substring(i + 2);
        }
        return toolName;
    }

    public boolean finished() {
        return finished;
    }

    public String sessionId() {
        return sessionId;
    }

    public List<String> tools() {
        return List.copyOf(tools);
    }

    public String error() {
        return error;
    }

    /** 최종 답. result 줄이 비어 있으면 흘려받은 글을 쓴다. */
    public String text() {
        return resultText == null || resultText.isBlank() ? streamed.toString() : resultText;
    }
}
