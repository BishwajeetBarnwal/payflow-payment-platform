-- Demo accounts so the platform can be tried straight after `docker compose up`
insert into accounts (account_number, owner_name, currency, balance, created_at, version)
values ('GB-ACC-001', 'Alice Smith', 'GBP', 1000.0000, current_timestamp, 0),
       ('GB-ACC-002', 'Bob Jones',   'GBP',  250.0000, current_timestamp, 0),
       ('EU-ACC-001', 'Chloe Martin', 'EUR', 500.0000, current_timestamp, 0);
