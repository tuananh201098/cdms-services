package com.ksynerx.cdms.service;

import com.ksynerx.cdms.dto.BatchSummaryDto;
import com.ksynerx.cdms.dto.BatchSummaryDto.ItemResult;
import com.ksynerx.cdms.dto.ProductSnapshotDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

@Service
public class ChangeService {

    private static final Logger log = LoggerFactory.getLogger(ChangeService.class);

    private final ChangeSaver changeSaver;
    private final Queue<ProductSnapshotDto> memoryRetryBuffer = new ConcurrentLinkedQueue<>();

    public ChangeService(ChangeSaver changeSaver) {
        this.changeSaver = changeSaver;
    }

    public BatchSummaryDto processBatch(String source, List<ProductSnapshotDto> snapshots) {
        List<ItemResult> items = new ArrayList<>();
        int created = 0, updated = 0, noChange = 0, stale = 0, dup = 0, failed = 0;

        for (ProductSnapshotDto snapshot : snapshots) {
            try {
                ItemResult res = saveSingleSynchronized(snapshot);
                items.add(res);
                switch (res.outcome()) {
                    case "STORED_CREATED" -> created++;
                    case "STORED_UPDATED" -> updated++;
                    case "SKIPPED_NO_CHANGE" -> noChange++;
                    case "SKIPPED_STALE_DATA" -> stale++;
                    case "SKIPPED_DUPLICATE_EVENT" -> dup++;
                }
            } catch (DataAccessException | TransactionException dbEx) {
                failed++;
                log.error("Database unavailable for sku={}, buffered in memory: {}", snapshot.partnerSku(), dbEx.getMessage());
                memoryRetryBuffer.offer(snapshot);
                items.add(new ItemResult(snapshot.partnerSku(), null, null, null, "BUFFERED_ON_DB_FAILURE"));
            } catch (Exception ex) {
                failed++;
                log.error("Failed processing sku={}: {}", snapshot.partnerSku(), ex.getMessage());
                items.add(new ItemResult(snapshot.partnerSku(), null, null, null, "FAILED: " + ex.getMessage()));
            }
        }
        return new BatchSummaryDto(source, snapshots.size(), created, updated, noChange, stale, dup, failed, items);
    }

    public ItemResult saveSingleSynchronized(ProductSnapshotDto snapshot) {
        String key = snapshot.partnerSku() != null ? snapshot.partnerSku().trim() : "UNKNOWN";
        synchronized (key.intern()) {
            return changeSaver.saveIfChanged(snapshot);
        }
    }

    @Scheduled(fixedDelayString = "${cdms.retry-interval-ms:10000}")
    public void drainBuffer() {
        ProductSnapshotDto next;
        while ((next = memoryRetryBuffer.poll()) != null) {
            try {
                saveSingleSynchronized(next);
            } catch (Exception ex) {
                log.warn("DB still unavailable, re-buffering sku={}", next.partnerSku());
                memoryRetryBuffer.offer(next);
                break;
            }
        }
    }

    public int getBufferSize() {
        return memoryRetryBuffer.size();
    }
}
