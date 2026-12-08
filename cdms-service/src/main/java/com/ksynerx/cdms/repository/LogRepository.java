package com.ksynerx.cdms.repository;

import com.ksynerx.cdms.entity.LogEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LogRepository extends JpaRepository<LogEntity, Long> {
    boolean existsByIdempotencyKey(String idempotencyKey);
    List<LogEntity> findByPartnerSkuOrderByIdDesc(String partnerSku, Pageable pageable);
    List<LogEntity> findAllByOrderByIdDesc(Pageable pageable);
    long countByChangeType(String changeType);
}
