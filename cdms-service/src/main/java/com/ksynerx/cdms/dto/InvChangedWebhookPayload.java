package com.ksynerx.cdms.dto;

import java.util.List;

public record InvChangedWebhookPayload(
        String event,
        String id,
        long timestamp,
        String warehouseCode,
        String changedReason,
        List<InvChangedItem> items
) {
    public record InvChangedItem(
            String unitCode,
            String sku,
            String partnerSKU,
            String conditionTypeCode,
            Integer changeQty
    ) {}
}
