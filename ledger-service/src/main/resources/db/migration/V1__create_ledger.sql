create table accounts (
    account_number  varchar(34)    primary key,
    owner_name      varchar(100)   not null,
    currency        varchar(3)     not null,
    balance         numeric(19, 4) not null,
    created_at      timestamp with time zone not null,
    version         bigint         not null,
    constraint ck_accounts_balance_non_negative check (balance >= 0)
);

create table ledger_entries (
    id              uuid           primary key,
    payment_id      uuid           not null,
    account_number  varchar(34)    not null references accounts (account_number),
    direction       varchar(6)     not null,
    amount          numeric(19, 4) not null,
    currency        varchar(3)     not null,
    created_at      timestamp with time zone not null,
    constraint uk_ledger_entry_payment_direction unique (payment_id, direction),
    constraint ck_ledger_entry_amount_positive check (amount > 0)
);

create index idx_ledger_entries_account on ledger_entries (account_number, created_at);

create table processed_payments (
    payment_id    uuid         primary key,
    status        varchar(20)  not null,
    reason        varchar(255),
    processed_at  timestamp with time zone not null
);
