package com.ksynerx.cdms.dto;

import java.util.List;

public record ExtPagedList<T>(
        int pageIndex,
        int pageSize,
        int totalCount,
        int totalPages,
        List<T> items
) {}
