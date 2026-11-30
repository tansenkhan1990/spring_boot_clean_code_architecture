CREATE TABLE outbox_events (
    id             UUID PRIMARY KEY,
    aggregate_type VARCHAR(64)  NOT NULL,
    aggregate_id   UUID         NOT NULL,
    event_type     VARCHAR(96)  NOT NULL,
    event_version  INTEGER      NOT NULL,
    topic          VARCHAR(128) NOT NULL,
    partition_key  VARCHAR(64)  NOT NULL,
    payload        TEXT         NOT NULL,
    headers        TEXT         NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    attempt_count  INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL,
    last_error     VARCHAR(512) NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    published_at   TIMESTAMPTZ  NULL,
    CONSTRAINT ck_outbox_version CHECK (event_version >= 1),
    CONSTRAINT ck_outbox_status CHECK (status IN ('PENDING', 'PUBLISHED', 'DEAD'))
);

CREATE INDEX ix_outbox_dispatch ON outbox_events (status, next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX ix_outbox_aggregate ON outbox_events (aggregate_type, aggregate_id);

CREATE TABLE inbox_messages (
    consumer_name VARCHAR(64) NOT NULL,
    event_id      UUID        NOT NULL,
    event_type    VARCHAR(96) NOT NULL,
    processed_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (consumer_name, event_id)
);

CREATE INDEX ix_inbox_processed_at ON inbox_messages (processed_at);
