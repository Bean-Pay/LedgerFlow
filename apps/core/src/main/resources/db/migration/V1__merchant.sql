
-- Create the merchant schema
CREATE SCHEMA IF NOT EXISTS merchant;

-- Create the merchants table
CREATE TABLE merchant.merchants (
                                    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                    name VARCHAR(255) NOT NULL,
                                    email VARCHAR(255) NOT NULL,
                                    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                                    fee_bps INTEGER NOT NULL,
                                    settlement_cutoff TIME NOT NULL,
                                    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                    version BIGINT NOT NULL DEFAULT 0,

                                    CONSTRAINT chk_merchant_status
                                        CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED')),

                                    CONSTRAINT chk_merchant_fee_bps
                                        CHECK (fee_bps BETWEEN 0 AND 10000)
);



-- Create the users table
CREATE TABLE merchant.users (
                                id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                email VARCHAR(255) NOT NULL UNIQUE,
                                password_hash VARCHAR(255) NOT NULL,
                                role VARCHAR(50) NOT NULL,
                                merchant_id UUID,
                                enabled BOOLEAN NOT NULL DEFAULT TRUE,
                                created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                version BIGINT NOT NULL DEFAULT 0,

                                CONSTRAINT fk_users_merchant
                                    FOREIGN KEY (merchant_id)
                                        REFERENCES merchant.merchants(id)
                                        ON DELETE RESTRICT
);



-- Create the api_keys table
CREATE TABLE merchant.api_keys (
                                   id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                   merchant_id UUID NOT NULL,
                                   key_prefix VARCHAR(32) NOT NULL,
                                   key_hash CHAR(64) NOT NULL UNIQUE,
                                   mode VARCHAR(10) NOT NULL,
                                   status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
                                   last_used_at TIMESTAMPTZ,
                                   created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                   updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                   version BIGINT NOT NULL DEFAULT 0,

                                   CONSTRAINT fk_api_keys_merchant
                                       FOREIGN KEY (merchant_id)
                                           REFERENCES merchant.merchants(id)
                                           ON DELETE RESTRICT,

                                   CONSTRAINT chk_api_key_mode
                                       CHECK (mode IN ('TEST', 'LIVE')),

                                   CONSTRAINT chk_api_key_status
                                       CHECK (status IN ('ACTIVE', 'REVOKED'))
);
