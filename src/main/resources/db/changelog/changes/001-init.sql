--liquibase formatted sql

--changeset saga:001-payments
CREATE TABLE payments (
    id               UUID PRIMARY KEY,
    order_id         UUID           NOT NULL UNIQUE,   -- one payment per order = idempotency
    amount           NUMERIC(19,2)  NOT NULL,
    currency         VARCHAR(3)     NOT NULL,
    status           VARCHAR(16)    NOT NULL,          -- COMPLETED / FAILED / REFUNDED
    failure_reason   VARCHAR(255),
    idempotency_key  VARCHAR(128)   NOT NULL UNIQUE,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now()
);
--rollback DROP TABLE payments;

--changeset saga:002-outbox
CREATE TABLE outbox (
    id             UUID PRIMARY KEY,
    aggregatetype  VARCHAR(255) NOT NULL,
    aggregateid    VARCHAR(255) NOT NULL,
    type           VARCHAR(255) NOT NULL,
    payload        JSONB        NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
--rollback DROP TABLE outbox;

--changeset saga:003-processed-events
CREATE TABLE processed_events (
    event_id      UUID PRIMARY KEY,
    processed_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
--rollback DROP TABLE processed_events;
