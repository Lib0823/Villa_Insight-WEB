package com.villainsight.rule.application;

import com.villainsight.rule.api.dto.RuleDtos.RuleCard;
import com.villainsight.rule.domain.Rule;
import com.villainsight.rule.domain.RuleRepository;
import com.villainsight.search.RuleSearchIndex;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 규정 검색: ES(nori) 우선, 실패하면 DB LIKE. */
@Slf4j
@Service
@RequiredArgsConstructor
public class RuleSearchService {

    private final RuleRepository repository;
    private final RuleSearchIndex index;
    private final RuleEngine engine;

    @Transactional(readOnly = true)
    public List<RuleCard> search(String q) {
        if (q == null || q.isBlank()) {
            return repository.findAllByOrderByIdAsc().stream().map(engine::toPlainCard).toList();
        }
        List<Rule> rules;
        try {
            List<Long> ids = index.search(q.trim());
            Map<Long, Rule> byId = repository.findAllById(ids).stream()
                    .collect(Collectors.toMap(Rule::getId, Function.identity()));
            rules = ids.stream().map(byId::get).filter(Objects::nonNull).toList();
        } catch (RuntimeException e) {
            log.warn("ES 검색 실패, DB 검색으로 대체: {}", e.getMessage());
            rules = repository.searchByText(q.trim());
        }
        return rules.stream().map(engine::toPlainCard).toList();
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional(readOnly = true)
    public void reindex() {
        try {
            index.rebuild(repository.findAllByOrderByIdAsc());
        } catch (RuntimeException e) {
            log.warn("ES 규정 인덱스 생성 실패(검색은 DB로 동작): {}", e.getMessage());
        }
    }

    @Transactional
    public RuleCard markVerified(Long id) {
        Rule rule = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("규정이 없습니다: " + id));
        rule.markVerified(LocalDate.now());
        return engine.toPlainCard(rule);
    }
}
