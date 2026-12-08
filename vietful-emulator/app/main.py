import base64
import hashlib
import hmac
import logging
import os
import random
import threading
import time

import requests
from fastapi import FastAPI, HTTPException, Query, Response, status

from app.models import (
    CreateProductDto,
    ExtPagedList,
    FaultConfigRequest,
    InvChangedWebhookPayload,
    ProductDto,
    UpdateProductDto,
)
from app.store import EmulatorStore

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("vietful-emulator")

WEBHOOK_SECRET = os.getenv("EMULATOR_WEBHOOK_SECRET", "ksynerx-vietful-secret-2026")
MUTATE_ENABLED = os.getenv("EMULATOR_MUTATE_ENABLED", "true").lower() == "true"
MUTATE_INTERVAL_SEC = max(1.0, int(os.getenv("EMULATOR_MUTATE_INTERVAL_MS", "10000")) / 1000.0)
PUSH_WEBHOOK = os.getenv("EMULATOR_PUSH_WEBHOOK", "true").lower() == "true"

store = EmulatorStore()
app = FastAPI(
    title="Vietful Inventory Service Emulator (Python + Faker)",
    version="1.0.0",
    docs_url="/swagger-ui.html",
)


def check_fault() -> None:
    if store.latency_ms > 0:
        time.sleep(store.latency_ms / 1000.0)
    if store.unavailable:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={"code": "VIETFUL_UNAVAILABLE", "errorMessage": "Simulated outage (503)"},
        )
    if store.error_rate_percent > 0 and random.randrange(100) < store.error_rate_percent:
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail={"code": "VIETFUL_INTERNAL_ERROR", "errorMessage": "Simulated transient error (500)"},
        )


def compute_hmac_base64(raw_body: str, secret: str) -> str:
    digest = hmac.new(secret.encode("utf-8"), raw_body.encode("utf-8"), hashlib.sha256).digest()
    return base64.b64encode(digest).decode("utf-8")


def send_webhook(payload: InvChangedWebhookPayload) -> None:
    raw_json = payload.model_dump_json()
    sig = compute_hmac_base64(raw_json, WEBHOOK_SECRET)
    with store.lock:
        targets = list(store.subscribers)
    for url in targets:
        if not url:
            continue
        try:
            requests.post(
                url,
                data=raw_json,
                headers={"Content-Type": "application/json", "x-vf-hmacsha256": sig},
                timeout=5,
            )
        except Exception as exc:
            logger.warning("Webhook delivery failed to %s: %s", url, exc)


def background_mutation_worker() -> None:
    while True:
        time.sleep(MUTATE_INTERVAL_SEC)
        if not MUTATE_ENABLED or store.unavailable:
            continue
        payload = store.mutate_random_product()
        if PUSH_WEBHOOK:
            send_webhook(payload)


@app.on_event("startup")
def start_background_worker() -> None:
    logger.info("Seeded %d fake Vietful products using Python Faker", len(store.products))
    threading.Thread(target=background_mutation_worker, daemon=True).start()


@app.get("/api/v1/Products/inventories", response_model=ExtPagedList)
def get_product_inventory(
    WarehouseCodes: str | None = Query(default=None),
    PartnerSKUs: str | None = Query(default=None),
    PageIndex: int = Query(default=0),
    PageSize: int = Query(default=10),
) -> ExtPagedList:
    check_fault()
    return store.query_inventories(WarehouseCodes, PartnerSKUs, PageIndex, PageSize)


@app.get("/api/v1/Products", response_model=list[ProductDto])
def get_product_list(
    Keyword: str | None = Query(default=None),
    PartnerSKUs: str | None = Query(default=None),
    SKUs: str | None = Query(default=None),
    PageIndex: int = Query(default=0),
    PageSize: int = Query(default=10),
) -> list[ProductDto]:
    check_fault()
    return store.query_products(Keyword, PartnerSKUs, SKUs, PageIndex, PageSize)


@app.post("/api/v1/Products", response_model=list[ProductDto], status_code=status.HTTP_201_CREATED)
def create_products(requests_body: list[CreateProductDto]) -> list[ProductDto]:
    check_fault()
    return store.create_products(requests_body)


@app.get("/api/v1/Products/{partnerSKU}", response_model=ProductDto)
def get_product_details(partnerSKU: str):
    check_fault()
    product = store.get_by_partner_sku(partnerSKU)
    return product or Response(status_code=status.HTTP_404_NOT_FOUND)


@app.put("/api/v1/Products/{product_id}", response_model=ProductDto)
def update_product(product_id: int, request_body: UpdateProductDto):
    check_fault()
    updated = store.update_product(product_id, request_body)
    return updated or Response(status_code=status.HTTP_404_NOT_FOUND)


@app.post("/emulator/admin/mutate", response_model=list[InvChangedWebhookPayload])
def trigger_mutations(
    count: int = Query(default=5),
    pushWebhook: bool = Query(default=True),
) -> list[InvChangedWebhookPayload]:
    events = []
    for _ in range(count):
        event = store.mutate_random_product()
        events.append(event)
        if pushWebhook:
            send_webhook(event)
    return events


@app.post("/emulator/admin/fault")
def configure_fault(req: FaultConfigRequest) -> dict:
    store.unavailable = req.unavailable
    store.error_rate_percent = max(0, min(100, req.errorRatePercent))
    store.latency_ms = max(0, req.artificialLatencyMs)
    return {
        "unavailable": store.unavailable,
        "errorRatePercent": store.error_rate_percent,
        "artificialLatencyMs": store.latency_ms,
    }
