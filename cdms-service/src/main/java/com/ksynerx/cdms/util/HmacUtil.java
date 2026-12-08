package com.ksynerx.cdms.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

public final class HmacUtil {

    public static final String HEADER_NAME = "x-vf-hmacsha256";

    private HmacUtil() {}

    public static String computeBase64Hmac(String rawBody, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot compute HMAC-SHA256", e);
        }
    }

    public static boolean isValid(String rawBody, String secret, String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return false;
        }
        String expected = computeBase64Hmac(rawBody, secret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                headerValue.trim().getBytes(StandardCharsets.UTF_8)
        );
    }
}
