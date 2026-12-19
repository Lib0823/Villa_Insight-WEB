package com.villainsight.chat.mcp;

import java.util.function.Function;
import tools.jackson.databind.JsonNode;

/**
 * MCP 로 내보내는 데이터 조회 도구 하나. 모두 읽기 전용이다.
 *
 * @param inputSchema JSON Schema (object)
 * @param handler     인자 → 결과 객체(JSON 으로 바꿔 돌려준다)
 */
public record McpTool(String name, String description, JsonNode inputSchema, Function<JsonNode, Object> handler) {
}
