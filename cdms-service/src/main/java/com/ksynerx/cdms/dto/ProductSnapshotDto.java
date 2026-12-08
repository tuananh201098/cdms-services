package com.ksynerx.cdms.dto;

import java.time.Instant;

public record ProductSnapshotDto(
        String partnerSku,
        String sku,
        String productName,
        String unitCode,
        String warehouseCode,
        Boolean isActive,
        Integer quantity,
        Instant sourceTimestamp,
        String idempotencyKey,
        String source
) {}
