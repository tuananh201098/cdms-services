package com.ksynerx.cdms.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "product")
public class ProductEntity {

    @Id
    @Column(name = "partner_sku")
    private String partnerSku;

    @Column(name = "sku")
    private String sku;

    @Column(name = "product_name")
    private String productName;

    @Column(name = "unit_code")
    private String unitCode;

    @Column(name = "warehouse_code")
    private String warehouseCode;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "content_hash", nullable = false)
    private String contentHash;

    @Column(name = "source_timestamp", nullable = false)
    private Instant sourceTimestamp;

    @JsonProperty("createDate")
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @JsonProperty("updateDate")
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getPartnerSku() { return partnerSku; }
    public void setPartnerSku(String partnerSku) { this.partnerSku = partnerSku; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public String getUnitCode() { return unitCode; }
    public void setUnitCode(String unitCode) { this.unitCode = unitCode; }
    public String getWarehouseCode() { return warehouseCode; }
    public void setWarehouseCode(String warehouseCode) { this.warehouseCode = warehouseCode; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public Instant getSourceTimestamp() { return sourceTimestamp; }
    public void setSourceTimestamp(Instant sourceTimestamp) { this.sourceTimestamp = sourceTimestamp; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
