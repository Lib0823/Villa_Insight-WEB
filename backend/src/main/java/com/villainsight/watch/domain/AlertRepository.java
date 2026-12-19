package com.villainsight.watch.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AlertRepository extends JpaRepository<Alert, Long> {

    List<Alert> findTop100ByOrderByCreatedAtDesc();

    long countByReadFalse();

    boolean existsByAlertTypeAndReadFalse(Alert.Type alertType);

    @Modifying
    @Query("update Alert a set a.read = true where a.read = false")
    int markAllRead();
}
