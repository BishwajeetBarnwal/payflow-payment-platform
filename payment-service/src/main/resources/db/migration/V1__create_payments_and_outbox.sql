create table payments (
    id               uuid primary key,
    idempotency_key  varchar(64)  not null,
    request_hash     varchar(64)  not null,
    payer_account    varchar(34)  not null,
    payee_account    varchar(34)  not null,
    amount           numeric(19, 4) not null,
    currency         varchar(3)   not null,
    status           varchar(20)  not null,
    failure_reason   varchar(255),
    created_at       timestamp with time zone not null,
    updated_at       timestamp with time zone not null,
    version          bigint       not null,
    constraint uk_payments_idempotency_key unique (idempotency_key)
);

create index idx_payments_status on payments (status);

create table outbox_events (
    id            uuid primary key,
    aggregate_id  uuid          not null,
    topic         varchar(100)  not null,
    event_key     varchar(100)  not null,
    payload       varchar(4000) not null,
    created_at    timestamp with time zone not null,
    published_at  timestamp with time zone
);

create index idx_outbox_pending on outbox_events (published_at, created_at);
