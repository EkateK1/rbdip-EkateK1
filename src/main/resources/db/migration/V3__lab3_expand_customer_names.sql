SET LOCAL lock_timeout = '5s';

ALTER TABLE customers
    ADD COLUMN first_name VARCHAR(255),
    ADD COLUMN last_name VARCHAR(255);

CREATE FUNCTION sync_customer_names() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    legacy_write BOOLEAN;
    separator INTEGER;
BEGIN
    IF TG_OP = 'INSERT' THEN
        legacy_write := NEW.full_name IS NOT NULL;
    ELSE
        legacy_write := NEW.full_name IS DISTINCT FROM OLD.full_name;
    END IF;

    IF legacy_write OR NEW.first_name IS NULL OR NEW.last_name IS NULL THEN
        separator := strpos(NEW.full_name, ' ');
        IF separator > 0 AND separator < length(NEW.full_name) THEN
            NEW.first_name := substr(NEW.full_name, 1, separator - 1);
            NEW.last_name := substr(NEW.full_name, separator + 1);
        ELSE
            NEW.first_name := NEW.full_name;
            NEW.last_name := '';
        END IF;
    ELSE
        NEW.full_name := NEW.first_name
            || CASE WHEN NEW.last_name = '' THEN '' ELSE ' ' || NEW.last_name END;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER customers_sync_names
BEFORE INSERT OR UPDATE OF full_name, first_name, last_name ON customers
FOR EACH ROW EXECUTE FUNCTION sync_customer_names();
