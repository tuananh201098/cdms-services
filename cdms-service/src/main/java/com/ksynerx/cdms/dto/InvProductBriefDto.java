package com.ksynerx.cdms.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.time.OffsetDateTime;

public record InvProductBriefDto(
        String warehouseCode,
        String partnerSKU,
        String sku,
        String unitCode,
        Integer availableQty,
        OffsetDateTime createDate,
        @JsonAlias("lastUpdatedDate") OffsetDateTime updateDate
) {}
