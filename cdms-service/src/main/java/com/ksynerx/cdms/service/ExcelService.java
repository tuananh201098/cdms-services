package com.ksynerx.cdms.service;

import com.ksynerx.cdms.dto.ProductSnapshotDto;
import com.ksynerx.cdms.util.HashUtil;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class ExcelService {

    private final DataFormatter formatter = new DataFormatter();

    public List<ProductSnapshotDto> parseExcel(MultipartFile file) throws IOException {
        byte[] bytes = file.getBytes();
        String fileHash = HashUtil.sha256(bytes);
        List<ProductSnapshotDto> list = new ArrayList<>();

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getPhysicalNumberOfRows() < 2) {
                return list;
            }

            Row header = sheet.getRow(sheet.getFirstRowNum());
            Map<String, Integer> cols = new HashMap<>();
            if (header != null) {
                for (Cell cell : header) {
                    String name = formatter.formatCellValue(cell);
                    if (name != null && !name.isBlank()) {
                        cols.put(name.trim().toLowerCase(Locale.ROOT).replace("_", ""), cell.getColumnIndex());
                    }
                }
            }
            if (!cols.containsKey("partnersku")) {
                throw new IllegalArgumentException("Excel file must contain a 'partnerSKU' column");
            }

            Instant fallbackTime = Instant.now();
            for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                String partnerSku = readString(row, cols.get("partnersku"));
                if (partnerSku == null) continue;

                Integer qty = readInt(row, cols.get("quantity"));
                if (qty == null) qty = readInt(row, cols.get("availableqty"));

                list.add(new ProductSnapshotDto(
                        partnerSku,
                        readString(row, cols.get("sku")),
                        readString(row, cols.get("productname")),
                        readString(row, cols.get("unitcode")),
                        readString(row, cols.get("warehousecode")),
                        readBoolean(row, cols.get("isactive")),
                        qty,
                        readInstant(row, cols.get("sourcetimestamp"), fallbackTime),
                        "excel:" + fileHash + ":row:" + r,
                        "EXCEL_UPLOAD"
                ));
            }
        }
        return list;
    }

    private String readString(Row row, Integer idx) {
        if (row == null || idx == null || row.getCell(idx) == null) return null;
        String val = formatter.formatCellValue(row.getCell(idx));
        return (val != null && !val.isBlank()) ? val.trim() : null;
    }

    private Integer readInt(Row row, Integer idx) {
        String str = readString(row, idx);
        if (str == null) return null;
        Cell cell = row.getCell(idx);
        return cell.getCellType() == CellType.NUMERIC
                ? (int) Math.round(cell.getNumericCellValue())
                : Integer.parseInt(str);
    }

    private Boolean readBoolean(Row row, Integer idx) {
        String str = readString(row, idx);
        return str != null ? Boolean.parseBoolean(str) : null;
    }

    private Instant readInstant(Row row, Integer idx, Instant fallback) {
        String str = readString(row, idx);
        if (str == null) return fallback;
        Cell cell = row.getCell(idx);
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getDateCellValue().toInstant();
        }
        try {
            return Instant.parse(str);
        } catch (Exception e) {
            try {
                return Instant.ofEpochSecond(Long.parseLong(str));
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
    }
}
