package com.ksynerx.cdms.controller;

import com.ksynerx.cdms.dto.BatchSummaryDto;
import com.ksynerx.cdms.dto.StatsDto;
import com.ksynerx.cdms.entity.LogEntity;
import com.ksynerx.cdms.entity.ProductEntity;
import com.ksynerx.cdms.repository.LogRepository;
import com.ksynerx.cdms.repository.ProductRepository;
import com.ksynerx.cdms.service.ChangeService;
import com.ksynerx.cdms.service.PollingService;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/cdms")
public class CdmsController {

    private final ProductRepository productRepo;
    private final LogRepository logRepo;
    private final ChangeService changeService;
    private final PollingService pollingService;

    public CdmsController(ProductRepository productRepo,
                          LogRepository logRepo,
                          ChangeService changeService,
                          PollingService pollingService) {
        this.productRepo = productRepo;
        this.logRepo = logRepo;
        this.changeService = changeService;
        this.pollingService = pollingService;
    }

    @GetMapping("/products")
    public List<ProductEntity> listProducts(
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return productRepo.findAllByOrderByUpdatedAtDesc(toPage(limit, offset));
    }

    @GetMapping("/products/{partnerSku}/changes")
    public List<LogEntity> listProductChanges(
            @PathVariable String partnerSku,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return logRepo.findByPartnerSkuOrderByIdDesc(partnerSku, toPage(limit, offset));
    }

    @GetMapping("/changes")
    public List<LogEntity> listAllChanges(
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return logRepo.findAllByOrderByIdDesc(toPage(limit, offset));
    }

    @GetMapping("/stats")
    public StatsDto getStats() {
        return new StatsDto(
                productRepo.count(),
                logRepo.count(),
                logRepo.countByChangeType("CREATED"),
                logRepo.countByChangeType("UPDATED"),
                changeService.getBufferSize(),
                pollingService.getLastSuccessAt(),
                pollingService.getLastStatus()
        );
    }

    @PostMapping("/poll/trigger")
    public BatchSummaryDto triggerPoll() {
        return pollingService.pollNow();
    }

    private PageRequest toPage(int limit, int offset) {
        int pageSize = Math.max(1, limit);
        return PageRequest.of(Math.max(0, offset) / pageSize, pageSize);
    }
}
