package com.ksynerx.cdms.service;

import com.ksynerx.cdms.dto.BatchSummaryDto;
import com.ksynerx.cdms.dto.ExtPagedList;
import com.ksynerx.cdms.dto.InvProductBriefDto;
import com.ksynerx.cdms.dto.ProductDto;
import com.ksynerx.cdms.dto.ProductSnapshotDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
public class PollingService {

    private static final Logger log = LoggerFactory.getLogger(PollingService.class);

    private final RestTemplate restTemplate;
    private final ChangeService changeService;

    @Value("${cdms.vietful-base-url}")
    private String vietfulBaseUrl;

    @Value("${cdms.polling-enabled:true}")
    private boolean pollingEnabled;

    @Value("${cdms.polling-page-size:25}")
    private int pageSize;

    private volatile Instant lastSuccessAt;
    private volatile String lastStatus = "NOT_STARTED";

    public PollingService(RestTemplate restTemplate, ChangeService changeService) {
        this.restTemplate = restTemplate;
        this.changeService = changeService;
    }

    @Scheduled(fixedDelayString = "${cdms.polling-interval-ms:15000}")
    public void scheduledPoll() {
        if (pollingEnabled) {
            pollNow();
        }
    }

    public BatchSummaryDto pollNow() {
        int totalReceived = 0, created = 0, updated = 0, noChange = 0, stale = 0, dup = 0, failed = 0;
        int pageIndex = 0;

        try {
            while (true) {
                int page = pageIndex;
                List<ProductDto> products = callWithRetry(() -> restTemplate.exchange(
                        vietfulBaseUrl + "/api/v1/Products?PageIndex=" + page + "&PageSize=" + pageSize,
                        HttpMethod.GET, null, new ParameterizedTypeReference<List<ProductDto>>() {}).getBody());
                if (products == null || products.isEmpty()) {
                    lastSuccessAt = Instant.now();
                    lastStatus = "COMPLETED";
                    break;
                }

                String partnerSkus = products.stream()
                        .map(ProductDto::partnerSKU)
                        .filter(Objects::nonNull)
                        .collect(Collectors.joining(","));

                ExtPagedList<InvProductBriefDto> invPage = callWithRetry(() -> restTemplate.exchange(
                        vietfulBaseUrl + "/api/v1/Products/inventories?PartnerSKUs=" + partnerSkus + "&PageIndex=0&PageSize=" + Math.max(pageSize, products.size()),
                        HttpMethod.GET, null, new ParameterizedTypeReference<ExtPagedList<InvProductBriefDto>>() {}).getBody());

                Map<String, InvProductBriefDto> invMap = new HashMap<>();
                if (invPage != null && invPage.items() != null) {
                    invPage.items().forEach(i -> invMap.putIfAbsent(i.partnerSKU(), i));
                }

                List<ProductSnapshotDto> batch = new ArrayList<>();
                Instant now = Instant.now();
                for (ProductDto p : products) {
                    InvProductBriefDto inv = invMap.get(p.partnerSKU());
                    String unit = (p.units() != null && !p.units().isEmpty())
                            ? p.units().get(0) : (inv != null ? inv.unitCode() : "CAI");
                    batch.add(new ProductSnapshotDto(
                            p.partnerSKU(), p.sku(), p.productName(), unit,
                            inv != null ? inv.warehouseCode() : "TTNC",
                            p.isActive(),
                            inv != null && inv.availableQty() != null ? inv.availableQty() : 0,
                            inv != null && inv.updateDate() != null ? inv.updateDate().toInstant() : now,
                            null, "SCHEDULED_POLL"
                    ));
                }

                BatchSummaryDto r = changeService.processBatch("SCHEDULED_POLL", batch);
                totalReceived += r.totalReceived();
                created += r.storedCreated();
                updated += r.storedUpdated();
                noChange += r.skippedNoChange();
                stale += r.skippedStale();
                dup += r.skippedDuplicateEvent();
                failed += r.failedCount();

                lastSuccessAt = Instant.now();
                if (products.size() < pageSize) {
                    lastStatus = "COMPLETED";
                    break;
                }
                lastStatus = "IN_PROGRESS";
                pageIndex++;
            }
            if (created > 0 || updated > 0) {
                log.info("Polling completed: received={}, created={}, updated={}", totalReceived, created, updated);
            }
        } catch (Exception ex) {
            lastStatus = "ERROR_RETRYING";
            log.warn("Polling failed at pageIndex={}: {}", pageIndex, ex.getMessage());
        }
        return new BatchSummaryDto("SCHEDULED_POLL", totalReceived, created, updated, noChange, stale, dup, failed, List.of());
    }

    private <T> T callWithRetry(Supplier<T> action) {
        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return action.get();
            } catch (RuntimeException ex) {
                lastError = ex;
                if (attempt < 3) {
                    try {
                        Thread.sleep(500L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw ex;
                    }
                }
            }
        }
        throw lastError;
    }

    public Instant getLastSuccessAt() { return lastSuccessAt; }
    public String getLastStatus() { return lastStatus; }
}
