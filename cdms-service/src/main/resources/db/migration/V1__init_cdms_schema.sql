CREATE TABLE IF NOT EXISTS product (
    partner_sku       VARCHAR(128) PRIMARY KEY,
    sku               VARCHAR(128),
    product_name      VARCHAR(512),
    unit_code         VARCHAR(64),
    warehouse_code    VARCHAR(64),
    is_active         BOOLEAN NOT NULL DEFAULT TRUE,
    quantity          INTEGER NOT NULL DEFAULT 0,
    content_hash      VARCHAR(64) NOT NULL,
    source_timestamp  TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS log (
    id                BIGSERIAL PRIMARY KEY,
    partner_sku       VARCHAR(128) NOT NULL,
    change_type       VARCHAR(16) NOT NULL,
    source            VARCHAR(32) NOT NULL,
    idempotency_key   VARCHAR(256) UNIQUE,
    new_hash          VARCHAR(64) NOT NULL,
    changed_fields    TEXT NOT NULL,
    source_timestamp  TIMESTAMPTZ NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_log_sku_hash_ts UNIQUE (partner_sku, new_hash, source_timestamp)
);
