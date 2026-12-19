package com.villainsight.chat.agent;

/** 답을 만드는 동안 오는 사건. 화면에 SSE 로 흘려보낸다. */
public interface ChatListener {

    /** 답 글 조각. */
    void onText(String delta);

    /** 데이터 도구를 부르기 시작했다(예: "get_region"). */
    void onTool(String toolName);
}
