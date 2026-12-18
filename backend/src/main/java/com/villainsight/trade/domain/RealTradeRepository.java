package com.villainsight.trade.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RealTradeRepository extends JpaRepository<RealTrade, Long> {

    @Query("""
            select t from RealTrade t
            where t.admCd = :admCd and t.kind = :kind and t.cancelled = false and t.dealDate >= :from
            order by t.dealDate desc
            """)
    List<RealTrade> findActive(@Param("admCd") String admCd, @Param("kind") TradeKind kind,
                               @Param("from") LocalDate from);

    @Query("""
            select t from RealTrade t
            where t.sggCd = :sggCd and t.umdNm = :umdNm and t.jibun = :jibun and t.kind = :kind
            order by t.dealDate desc
            """)
    List<RealTrade> findByAddress(@Param("sggCd") String sggCd, @Param("umdNm") String umdNm,
                                  @Param("jibun") String jibun, @Param("kind") TradeKind kind);

    @Query("""
            select t from RealTrade t
            where t.kind = :kind and t.cancelled = false and t.createdAt >= :since and t.admCd is not null
            order by t.dealDate desc
            """)
    List<RealTrade> findCreatedSince(@Param("kind") TradeKind kind, @Param("since") OffsetDateTime since,
                                     Pageable pageable);

    @Query("""
            select t from RealTrade t
            where t.admCd = :admCd and t.cancelled = false
            order by t.dealDate desc
            """)
    List<RealTrade> findRecentInRegion(@Param("admCd") String admCd, Pageable pageable);

    long countByKind(TradeKind kind);
}
