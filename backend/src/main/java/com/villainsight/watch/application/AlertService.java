package com.villainsight.watch.application;

import com.villainsight.watch.domain.Alert;
import com.villainsight.watch.domain.AlertRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 알림 저장소. 같은 dedupKey 는 한 번만 만든다. */
@Service
@RequiredArgsConstructor
public class AlertService {

    private final JdbcTemplate jdbc;
    private final AlertRepository repository;

    public boolean create(Alert.Type type, String title, String body, String link, String dedupKey) {
        return jdbc.update("""
                INSERT INTO alert (alert_type, title, body, link, dedup_key) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (dedup_key) DO NOTHING
                """, type.name(), title, body, link, dedupKey) > 0;
    }

    @Transactional(readOnly = true)
    /** 같은 종류의 읽지 않은 알림이 이미 있는가. */
    public boolean hasUnread(Alert.Type type) {
        return repository.existsByAlertTypeAndReadFalse(type);
    }

    public List<Alert> recent() {
        return repository.findTop100ByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return repository.countByReadFalse();
    }

    @Transactional
    public void markRead(Long id) {
        repository.findById(id).ifPresent(Alert::markRead);
    }

    @Transactional
    public int markAllRead() {
        return repository.markAllRead();
    }
}
