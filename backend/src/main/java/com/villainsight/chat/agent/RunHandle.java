package com.villainsight.chat.agent;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** 실행 중인 답 하나를 취소하는 손잡이. 화면 연결이 끊기면 서비스가 cancel 을 부른다. */
public final class RunHandle {

    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicReference<Process> process = new AtomicReference<>();

    public void attach(Process p) {
        process.set(p);
        if (cancelled.get()) {
            p.destroyForcibly();
        }
    }

    public void cancel() {
        cancelled.set(true);
        Process p = process.get();
        if (p != null) {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
        }
    }

    public boolean cancelled() {
        return cancelled.get();
    }
}
