package com.ksynerx.cdms.repository;

import com.ksynerx.cdms.entity.ProductEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductRepository extends JpaRepository<ProductEntity, String> {
    List<ProductEntity> findAllByOrderByUpdatedAtDesc(Pageable pageable);
}
