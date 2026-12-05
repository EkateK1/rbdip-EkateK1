SET LOCAL lock_timeout = '5s';

UPDATE customers
SET full_name = full_name
WHERE first_name IS NULL OR last_name IS NULL;

ALTER TABLE customers
    ALTER COLUMN first_name SET NOT NULL,
    ALTER COLUMN last_name SET NOT NULL,
    ADD CONSTRAINT customers_name_contact_unique
        UNIQUE NULLS NOT DISTINCT (first_name, last_name, address, phone);
