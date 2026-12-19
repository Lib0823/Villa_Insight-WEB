package com.villainsight.chat.agent;

import java.util.List;
import java.util.UUID;

/**
 * 한 차례 요청.
 *
 * @param sessionId    엔진 쪽 대화 id. resume 이 false 면 이 id 로 새 대화를 연다
 * @param resume       이전 대화를 이어 가는가
 * @param prompt       사용자 메시지
 * @param systemPrompt 서비스 설명 + 지금 화면 맥락
 * @param tools        엔진이 써도 되는 데이터 도구 이름(MCP)
 */
public record ChatRequest(UUID sessionId, boolean resume, String prompt, String systemPrompt, List<String> tools) {
}
