ALTER TABLE merchant.api_keys
ALTER COLUMN key_hash TYPE VARCHAR(64)
USING rtrim(key_hash)::VARCHAR(64);