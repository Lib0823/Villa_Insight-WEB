package com.villainsight.watch.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WatchItemRepository extends JpaRepository<WatchItem, Long> {

    List<WatchItem> findByTargetTypeOrderByCreatedAtDesc(WatchItem.TargetType type);

    Optional<WatchItem> findByTargetTypeAndTargetId(WatchItem.TargetType type, String targetId);
}
