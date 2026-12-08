package com.ksynerx.cdms.util;

import com.ksynerx.cdms.dto.ProductSnapshotDto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Objects;

public final class HashUtil {

    private HashUtil() {}

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot compute SHA-256", e);
        }
    }

    public static String sha256(String text) {
        return sha256(Objects.toString(text, "").getBytes(StandardCharsets.UTF_8));
    }

    public static String hashProduct(ProductSnapshotDto p) {
        String combined = String.join("|",
                clean(p.partnerSku()),
                clean(p.sku()),
                clean(p.productName()),
                clean(p.unitCode()),
                clean(p.warehouseCode()),
                String.valueOf(p.isActive() == null ? Boolean.TRUE : p.isActive()),
                String.valueOf(p.quantity() == null ? 0 : p.quantity())
        );
        return sha256(combined);
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
