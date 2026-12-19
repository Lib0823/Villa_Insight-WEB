package com.villainsight.chat.agent;

import java.util.List;

/**
 * 한 차례 결과.
 *
 * @param text      최종 답
 * @param sessionId 엔진이 실제로 쓴 대화 id (다음 차례 resume 용)
 * @param tools     이번 답에서 부른 도구 이름
 * @param error     실패면 사용자에게 보일 이유, 성공이면 null
 */
public record ChatResult(String text, String sessionId, List<String> tools, String error) {

    public boolean ok() {
        return error == null;
    }
}
