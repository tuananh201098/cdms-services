package com.ksynerx.cdms.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ksynerx.cdms.dto.BatchSummaryDto.ItemResult;
import com.ksynerx.cdms.dto.ProductSnapshotDto;
import com.ksynerx.cdms.entity.LogEntity;
import com.ksynerx.cdms.entity.ProductEntity;
import com.ksynerx.cdms.repository.LogRepository;
import com.ksynerx.cdms.repository.ProductRepository;
import com.ksynerx.cdms.util.HashUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@Service
public class ChangeSaver {

    private final ProductRepository productRepo;
    private final LogRepository logRepo;
    private final ObjectMapper objectMapper;

    public ChangeSaver(ProductRepository productRepo, LogRepository logRepo, ObjectMapper objectMapper) {
        this.productRepo = productRepo;
        this.logRepo = logRepo;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ItemResult saveIfChanged(ProductSnapshotDto raw) {
        if (raw.partnerSku() == null || raw.partnerSku().isBlank()) {
            throw new IllegalArgumentException("partnerSku must not be blank");
        }

        String skuKey = raw.partnerSku().trim();
        String eventKey = raw.idempotencyKey();
        if (eventKey != null && !eventKey.isBlank() && logRepo.existsByIdempotencyKey(eventKey)) {
            return new ItemResult(skuKey, "SKIPPED_DUPLICATE_EVENT", null, null, "Duplicate idempotencyKey: " + eventKey);
        }

        ProductEntity existing = productRepo.findById(skuKey).orElse(null);
        ProductSnapshotDto merged = mergeWithExisting(existing, raw);

        if (existing != null && merged.sourceTimestamp().isBefore(existing.getSourceTimestamp())) {
            return new ItemResult(skuKey, "SKIPPED_STALE_DATA", existing.getContentHash(), null,
                    "Incoming timestamp " + merged.sourceTimestamp() + " < stored " + existing.getSourceTimestamp());
        }

        String newHash = HashUtil.hashProduct(merged);
        if (existing != null && newHash.equals(existing.getContentHash())) {
            return new ItemResult(skuKey, "SKIPPED_NO_CHANGE", newHash, null, "Content hash unchanged");
        }

        String changeType = existing == null ? "CREATED" : "UPDATED";
        String outcome = existing == null ? "STORED_CREATED" : "STORED_UPDATED";
        String diffJson = buildDiffJson(existing, merged);

        Instant now = Instant.now();
        ProductEntity product = existing != null ? existing : new ProductEntity();
        product.setPartnerSku(merged.partnerSku());
        product.setSku(merged.sku());
        product.setProductName(merged.productName());
        product.setUnitCode(merged.unitCode());
        product.setWarehouseCode(merged.warehouseCode());
        product.setActive(merged.isActive() == null || merged.isActive());
        product.setQuantity(merged.quantity() == null ? 0 : merged.quantity());
        product.setContentHash(newHash);
        product.setSourceTimestamp(merged.sourceTimestamp());
        if (existing == null) {
            product.setCreatedAt(now);
        }
        product.setUpdatedAt(now);
        productRepo.save(product);

        LogEntity logEntry = new LogEntity();
        logEntry.setPartnerSku(merged.partnerSku());
        logEntry.setChangeType(changeType);
        logEntry.setSource(merged.source());
        logEntry.setIdempotencyKey(eventKey);
        logEntry.setNewHash(newHash);
        logEntry.setChangedFields(diffJson);
        logEntry.setSourceTimestamp(merged.sourceTimestamp());
        logEntry.setCreatedAt(now);
        logEntry.setUpdatedAt(now);
        LogEntity savedLog = logRepo.save(logEntry);

        return new ItemResult(skuKey, outcome, newHash, savedLog.getId(), changeType);
    }

    private ProductSnapshotDto mergeWithExisting(ProductEntity existing, ProductSnapshotDto in) {
        Instant ts = in.sourceTimestamp() != null ? in.sourceTimestamp() : Instant.now();
        if (existing == null) {
            String skuKey = in.partnerSku().trim();
            return new ProductSnapshotDto(
                    skuKey,
                    orFallback(in.sku(), skuKey),
                    orFallback(in.productName(), skuKey),
                    orFallback(in.unitCode(), "CAI"),
                    in.warehouseCode(),
                    in.isActive() != null ? in.isActive() : Boolean.TRUE,
                    in.quantity() != null ? in.quantity() : 0,
                    ts,
                    in.idempotencyKey(),
                    in.source()
            );
        }
        return new ProductSnapshotDto(
                existing.getPartnerSku(),
                orFallback(in.sku(), existing.getSku()),
                orFallback(in.productName(), existing.getProductName()),
                orFallback(in.unitCode(), existing.getUnitCode()),
                in.warehouseCode() != null ? in.warehouseCode() : existing.getWarehouseCode(),
                in.isActive() != null ? in.isActive() : existing.isActive(),
                in.quantity() != null ? in.quantity() : existing.getQuantity(),
                ts,
                in.idempotencyKey(),
                in.source()
        );
    }

    private String buildDiffJson(ProductEntity existing, ProductSnapshotDto incoming) {
        Map<String, Object> diffs = new LinkedHashMap<>();
        if (existing == null) {
            diffs.put("created", incoming.partnerSku());
        } else {
            addIfChanged(diffs, "sku", existing.getSku(), incoming.sku());
            addIfChanged(diffs, "productName", existing.getProductName(), incoming.productName());
            addIfChanged(diffs, "unitCode", existing.getUnitCode(), incoming.unitCode());
            addIfChanged(diffs, "warehouseCode", existing.getWarehouseCode(), incoming.warehouseCode());
            addIfChanged(diffs, "isActive", existing.isActive(), incoming.isActive());
            addIfChanged(diffs, "quantity", existing.getQuantity(), incoming.quantity());
        }
        try {
            return objectMapper.writeValueAsString(diffs);
        } catch (Exception e) {
            return "{}";
        }
    }

    private void addIfChanged(Map<String, Object> diffs, String field, Object oldVal, Object newVal) {
        if (!Objects.equals(oldVal, newVal)) {
            diffs.put(field, Map.of("old", oldVal == null ? "" : oldVal, "new", newVal == null ? "" : newVal));
        }
    }

    private String orFallback(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }
}
