-- Hibernate maps Java Strings to PostgreSQL VARCHAR. Normalize CHAR columns so
-- schema validation agrees with the entity mappings.
ALTER TABLE refresh_tokens ALTER COLUMN token_hash TYPE VARCHAR(64);

ALTER TABLE products ALTER COLUMN currency TYPE VARCHAR(3);
ALTER TABLE shopping_carts ALTER COLUMN currency TYPE VARCHAR(3);
ALTER TABLE cart_items ALTER COLUMN currency TYPE VARCHAR(3);
ALTER TABLE orders ALTER COLUMN currency TYPE VARCHAR(3);
ALTER TABLE payments ALTER COLUMN currency TYPE VARCHAR(3);
ALTER TABLE idempotency_records ALTER COLUMN request_fingerprint TYPE VARCHAR(64);
