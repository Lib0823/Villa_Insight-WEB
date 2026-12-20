package com.villainsight.listing.domain;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ListingRepository extends JpaRepository<Listing, Long> {

    Optional<Listing> findBySourceAndExternalId(ListingSource source, String externalId);

    @Query("""
            select l from Listing l
            where l.status = com.villainsight.listing.domain.Listing.Status.ACTIVE
              and (:admCd is null or l.admCd = :admCd)
              and (:sggCd is null or l.sggCd = :sggCd)
              and l.source in :sources
              and (:maxPrice is null or l.askingPrice <= :maxPrice)
            order by l.createdAt desc
            """)
    List<Listing> search(@Param("admCd") String admCd, @Param("sggCd") String sggCd,
                         @Param("sources") Collection<ListingSource> sources, @Param("maxPrice") Long maxPrice,
                         Pageable pageable);

    List<Listing> findByCreatedAtAfterAndStatus(OffsetDateTime since, Listing.Status status);

    List<Listing> findBySourceAndStatus(ListingSource source, Listing.Status status);

    List<Listing> findByIdIn(Collection<Long> ids);
}
