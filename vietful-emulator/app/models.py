from datetime import datetime
from pydantic import BaseModel


class ProductDto(BaseModel):
    productId: int
    sku: str | None = None
    partnerSKU: str | None = None
    productName: str | None = None
    isActive: bool | None = None
    units: list[str] = []
    createDate: datetime
    updateDate: datetime


class CreateProductDto(BaseModel):
    unitCode: str | None = None
    sku: str | None = None
    partnerSKU: str | None = None
    productName: str | None = None


class UpdateProductDto(BaseModel):
    unitCode: str | None = None
    productName: str | None = None


class InvProductBriefDto(BaseModel):
    warehouseCode: str | None = None
    partnerSKU: str | None = None
    sku: str | None = None
    unitCode: str | None = None
    availableQty: int
    createDate: datetime
    updateDate: datetime


class ExtPagedList(BaseModel):
    pageIndex: int
    pageSize: int
    totalCount: int
    totalPages: int
    items: list[InvProductBriefDto]


class InvChangedItemDto(BaseModel):
    unitCode: str
    sku: str
    partnerSKU: str
    conditionTypeCode: str
    changeQty: int


class InvChangedWebhookPayload(BaseModel):
    event: str
    id: str
    timestamp: int
    warehouseCode: str
    changedReason: str
    items: list[InvChangedItemDto]


class FaultConfigRequest(BaseModel):
    unavailable: bool = False
    errorRatePercent: int = 0
    artificialLatencyMs: int = 0
