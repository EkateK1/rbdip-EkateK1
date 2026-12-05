SET LOCAL lock_timeout = '5s';

DROP TRIGGER customers_sync_names ON customers;
DROP FUNCTION sync_customer_names();

ALTER TABLE customers DROP COLUMN full_name;
