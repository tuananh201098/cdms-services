package com.ksynerx.cdms.controller;

import com.ksynerx.cdms.dto.ProductSnapshotDto;
import com.ksynerx.cdms.service.ChangeService;
import com.ksynerx.cdms.service.ExcelService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/cdms/uploads")
public class ExcelController {

    private final ExcelService excelService;
    private final ChangeService changeService;

    public ExcelController(ExcelService excelService, ChangeService changeService) {
        this.excelService = excelService;
        this.changeService = changeService;
    }

    @PostMapping(value = "/excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadExcel(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("code", "EMPTY_FILE", "errorMessage", "Uploaded Excel file is empty"));
        }
        try {
            List<ProductSnapshotDto> batch = excelService.parseExcel(file);
            return ResponseEntity.ok(changeService.processBatch("EXCEL_UPLOAD", batch));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("code", "INVALID_EXCEL", "errorMessage", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("code", "EXCEL_ERROR", "errorMessage", e.getMessage()));
        }
    }
}
