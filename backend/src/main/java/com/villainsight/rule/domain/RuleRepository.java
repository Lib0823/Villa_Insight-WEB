package com.villainsight.rule.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RuleRepository extends JpaRepository<Rule, Long> {

    List<Rule> findAllByOrderByIdAsc();

    @Query("""
            select r from Rule r
            where lower(r.title) like lower(concat('%', :q, '%'))
               or lower(r.description) like lower(concat('%', :q, '%'))
               or lower(r.tags) like lower(concat('%', :q, '%'))
            order by r.id
            """)
    List<Rule> searchByText(@Param("q") String q);
}
