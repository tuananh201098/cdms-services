package com.ksynerx.cdms.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ksynerx.cdms.dto.BatchSummaryDto;
import com.ksynerx.cdms.dto.InvChangedWebhookPayload;
import com.ksynerx.cdms.dto.ProductSnapshotDto;
import com.ksynerx.cdms.service.ChangeService;
import com.ksynerx.cdms.util.HmacUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/cdms/webhooks")
public class WebhookController {

    private final ObjectMapper objectMapper;
    private final ChangeService changeService;

    @Value("${cdms.webhook-secret}")
    private String webhookSecret;

    @Value("${cdms.webhook-verify-signature:true}")
    private boolean verifySignature;

    public WebhookController(ObjectMapper objectMapper, ChangeService changeService) {
        this.objectMapper = objectMapper;
        this.changeService = changeService;
    }

    @PostMapping("/vietful")
    public ResponseEntity<?> receiveWebhook(
            @RequestHeader(value = HmacUtil.HEADER_NAME, required = false) String signature,
            @RequestBody String rawBody) {

        if (verifySignature && !HmacUtil.isValid(rawBody, webhookSecret, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", "INVALID_HMAC", "errorMessage", "Invalid or missing x-vf-hmacsha256 signature"));
        }

        InvChangedWebhookPayload payload;
        try {
            payload = objectMapper.readValue(rawBody, InvChangedWebhookPayload.class);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("code", "INVALID_PAYLOAD", "errorMessage", "Malformed JSON: " + e.getMessage()));
        }

        if (payload.items() == null || payload.items().isEmpty()) {
            return ResponseEntity.ok(new BatchSummaryDto("WEBHOOK_CALLBACK", 0, 0, 0, 0, 0, 0, 0, List.of()));
        }

        Instant eventTime = payload.timestamp() > 0 ? Instant.ofEpochSecond(payload.timestamp()) : Instant.now();
        List<ProductSnapshotDto> batch = new ArrayList<>();
        for (InvChangedWebhookPayload.InvChangedItem item : payload.items()) {
            String key = (payload.id() != null && !payload.id().isBlank())
                    ? "webhook:" + payload.id() + ":" + item.partnerSKU()
                    : null;
            batch.add(new ProductSnapshotDto(
                    item.partnerSKU(), item.sku(), null, item.unitCode(),
                    payload.warehouseCode(), null, item.changeQty(),
                    eventTime, key, "WEBHOOK_CALLBACK"
            ));
        }
        return ResponseEntity.ok(changeService.processBatch("WEBHOOK_CALLBACK", batch));
    }
}
