import math
import os
import random
import threading
import time
import uuid
from datetime import datetime, timezone

from faker import Faker

from app.models import (
    CreateProductDto,
    ExtPagedList,
    InvChangedItemDto,
    InvChangedWebhookPayload,
    InvProductBriefDto,
    ProductDto,
    UpdateProductDto,
)

WAREHOUSES = ["TTNC", "KV3", "TNA"]
UNITS = ["CAI", "HOP", "THUNG", "SET"]
REASONS = ["RECEIVING_COMPLETED", "PACKING_COMPLETED", "ADJUSTMENT_COMPLETED", "QUICK_STORE"]


def _split_csv(value: str | None) -> set[str]:
    return {x.strip() for x in value.split(",") if x.strip()} if value else set()


class EmulatorStore:
    def __init__(self) -> None:
        self.faker = Faker()
        self.lock = threading.Lock()
        self.id_seq = 1000
        self.products: dict[str, dict] = {}
        self.subscribers: list[str] = [
            os.getenv("EMULATOR_WEBHOOK_TARGET_URL", "http://localhost:8080/api/v1/cdms/webhooks/vietful")
        ]
        self.unavailable = False
        self.error_rate_percent = 0
        self.latency_ms = 0

        for _ in range(int(os.getenv("EMULATOR_SEED_COUNT", "50"))):
            rec = self._new_fake_product()
            self.products[rec["partnerSKU"]] = rec

    def _new_fake_product(self) -> dict:
        self.id_seq += 1
        pid = self.id_seq
        now = datetime.now(timezone.utc)
        return {
            "productId": pid,
            "sku": f"SKU-{pid}",
            "partnerSKU": f"VF-{pid}-{self.faker.bothify(text='????').upper()}",
            "productName": f"{self.faker.word().title()} {self.faker.word().title()} {self.faker.bothify(text='##')}",
            "isActive": True,
            "unitCode": random.choice(UNITS),
            "warehouseCode": random.choice(WAREHOUSES),
            "availableQty": random.randint(20, 500),
            "createDate": now,
            "updateDate": now,
        }

    def _to_product_dto(self, r: dict) -> ProductDto:
        return ProductDto(
            productId=r["productId"],
            sku=r["sku"],
            partnerSKU=r["partnerSKU"],
            productName=r["productName"],
            isActive=r["isActive"],
            units=[r["unitCode"]],
            createDate=r["createDate"],
            updateDate=r["updateDate"],
        )

    def _to_inv_dto(self, r: dict) -> InvProductBriefDto:
        return InvProductBriefDto(
            warehouseCode=r["warehouseCode"],
            partnerSKU=r["partnerSKU"],
            sku=r["sku"],
            unitCode=r["unitCode"],
            availableQty=r["availableQty"],
            createDate=r["createDate"],
            updateDate=r["updateDate"],
        )

    def query_products(
        self,
        keyword: str | None,
        partner_skus: str | None,
        skus: str | None,
        page_index: int,
        page_size: int,
    ) -> list[ProductDto]:
        p_set, s_set = _split_csv(partner_skus), _split_csv(skus)
        kw = keyword.strip().lower() if keyword else None

        with self.lock:
            rows = sorted(self.products.values(), key=lambda x: x["productId"])

        filtered = [
            r for r in rows
            if (not p_set or r["partnerSKU"] in p_set)
            and (not s_set or r["sku"] in s_set)
            and (not kw or kw in r["productName"].lower() or kw in r["sku"].lower() or kw in r["partnerSKU"].lower())
        ]
        start = min(page_index * page_size, len(filtered))
        end = min(start + page_size, len(filtered))
        return [self._to_product_dto(r) for r in filtered[start:end]]

    def get_by_partner_sku(self, partner_sku: str) -> ProductDto | None:
        with self.lock:
            row = self.products.get(partner_sku)
            return self._to_product_dto(row) if row else None

    def create_products(self, requests: list[CreateProductDto]) -> list[ProductDto]:
        created = []
        now = datetime.now(timezone.utc)
        with self.lock:
            for req in requests:
                self.id_seq += 1
                pid = self.id_seq
                p_sku = req.partnerSKU.strip() if req.partnerSKU and req.partnerSKU.strip() else f"PSKU-{self.faker.random_number(digits=6, fix_len=True)}"
                row = {
                    "productId": pid,
                    "sku": req.sku or p_sku,
                    "partnerSKU": p_sku,
                    "productName": req.productName or f"{self.faker.word().title()} {self.faker.word().title()}",
                    "isActive": True,
                    "unitCode": req.unitCode or "CAI",
                    "warehouseCode": WAREHOUSES[0],
                    "availableQty": 100,
                    "createDate": now,
                    "updateDate": now,
                }
                self.products[p_sku] = row
                created.append(self._to_product_dto(row))
        return created

    def update_product(self, product_id: int, req: UpdateProductDto) -> ProductDto | None:
        with self.lock:
            row = next((r for r in self.products.values() if r["productId"] == product_id), None)
            if not row:
                return None
            if req.productName is not None:
                row["productName"] = req.productName
            if req.unitCode is not None:
                row["unitCode"] = req.unitCode
            row["updateDate"] = datetime.now(timezone.utc)
            return self._to_product_dto(row)

    def query_inventories(
        self,
        warehouse_codes: str | None,
        partner_skus: str | None,
        page_index: int,
        page_size: int,
    ) -> ExtPagedList:
        wh_set, p_set = _split_csv(warehouse_codes), _split_csv(partner_skus)

        with self.lock:
            rows = sorted(self.products.values(), key=lambda x: x["productId"])

        items = [
            self._to_inv_dto(r) for r in rows
            if (not wh_set or r["warehouseCode"] in wh_set)
            and (not p_set or r["partnerSKU"] in p_set)
        ]
        total_count = len(items)
        total_pages = 1 if page_size <= 0 else math.ceil(total_count / page_size)
        start = min(page_index * page_size, total_count)
        end = min(start + page_size, total_count)
        return ExtPagedList(
            pageIndex=page_index,
            pageSize=page_size,
            totalCount=total_count,
            totalPages=total_pages,
            items=items[start:end],
        )

    def mutate_random_product(self) -> InvChangedWebhookPayload:
        with self.lock:
            if not self.products or random.randrange(100) < 25:
                target = self._new_fake_product()
                self.products[target["partnerSKU"]] = target
            else:
                target = random.choice(list(self.products.values()))
                delta = random.randint(-15, 40) or 5
                target["availableQty"] = max(0, target["availableQty"] + delta)
                if random.randrange(10) < 2:
                    target["productName"] = f"{self.faker.word().title()} {self.faker.word().title()}"
                target["updateDate"] = datetime.now(timezone.utc)

            return InvChangedWebhookPayload(
                event="INV_CHANGED",
                id=str(uuid.uuid4()),
                timestamp=int(time.time()),
                warehouseCode=target["warehouseCode"],
                changedReason=random.choice(REASONS),
                items=[
                    InvChangedItemDto(
                        unitCode=target["unitCode"],
                        sku=target["sku"],
                        partnerSKU=target["partnerSKU"],
                        conditionTypeCode="NEW",
                        changeQty=target["availableQty"],
                    )
                ],
            )
