package com.ksynerx.cdms.dto;

import java.util.List;

public record ProductDto(
        String sku,
        String partnerSKU,
        String productName,
        Boolean isActive,
        List<String> units
) {}
