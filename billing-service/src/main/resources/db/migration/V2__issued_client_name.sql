-- Set when an invoice is issued, so that renaming a client later does not change it.
ALTER TABLE invoice ADD COLUMN client_name text;

UPDATE invoice i
SET client_name = r.client_name
FROM rate_card r
WHERE r.client_id = i.client_id AND i.status = 'ISSUED';

ALTER TABLE invoice ADD CHECK ((status = 'ISSUED') = (client_name IS NOT NULL));
