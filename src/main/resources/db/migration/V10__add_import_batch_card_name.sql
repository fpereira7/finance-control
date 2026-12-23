-- One statement per card and month. The card is the part of the file name before the date.
ALTER TABLE import_batches ADD COLUMN card_name VARCHAR(255);

UPDATE import_batches
SET card_name = COALESCE(
    NULLIF(btrim(regexp_replace(file_name, '(20|19)[0-9]{2}-[0-9]{2}.*$', ''), ' _.-'), ''),
    'Cartão');

ALTER TABLE import_batches ALTER COLUMN card_name SET NOT NULL;

DROP INDEX uk_import_batches_user_reference_period;

CREATE UNIQUE INDEX uk_import_batches_user_card_reference_period
    ON import_batches (user_id, lower(card_name), reference_year, reference_month);
