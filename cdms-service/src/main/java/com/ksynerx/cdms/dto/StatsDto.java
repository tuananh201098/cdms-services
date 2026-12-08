package com.ksynerx.cdms.dto;

import java.time.Instant;

public record StatsDto(
        long totalProducts,
        long totalChangesStored,
        long createdChanges,
        long updatedChanges,
        long pendingBufferSize,
        Instant lastPollingSuccessAt,
        String lastPollingStatus
) {}
