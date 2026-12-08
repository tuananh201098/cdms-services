package com.ksynerx.cdms.dto;

import java.util.List;

public record BatchSummaryDto(
        String source,
        int totalReceived,
        int storedCreated,
        int storedUpdated,
        int skippedNoChange,
        int skippedStale,
        int skippedDuplicateEvent,
        int failedCount,
        List<ItemResult> items
) {
    public record ItemResult(
            String partnerSku,
            String outcome,
            String contentHash,
            Long changeLogId,
            String detail
    ) {}
}
