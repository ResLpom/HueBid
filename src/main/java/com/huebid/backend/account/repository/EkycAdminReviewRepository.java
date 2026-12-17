package com.huebid.backend.account.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.XacMinhEkyc;
import jakarta.persistence.LockModeType;

public interface EkycAdminReviewRepository extends JpaRepository<XacMinhEkyc, Long> {
    Page<XacMinhEkyc> findByTrangThai(TrangThaiEkyc status, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from XacMinhEkyc e where e.maEkyc = :id")
    Optional<XacMinhEkyc> lockForReview(@Param("id") Long id);
}
