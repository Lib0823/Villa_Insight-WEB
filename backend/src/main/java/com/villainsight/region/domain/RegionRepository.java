package com.villainsight.region.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegionRepository extends JpaRepository<Region, String> {

    List<Region> findBySidoCd(String sidoCd);

    List<Region> findBySggCd(String sggCd);

    @Query("select r from Region r where r.fullNm like concat('%', :q, '%') order by r.admCd")
    List<Region> searchByName(@Param("q") String q);

    @Query("select distinct r.sidoCd from Region r")
    List<String> findSidoCodes();
}
