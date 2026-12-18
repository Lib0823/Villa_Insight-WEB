package com.villainsight.region.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LegalDongRepository extends JpaRepository<LegalDong, Long> {

    List<LegalDong> findBySggCd(String sggCd);
}
