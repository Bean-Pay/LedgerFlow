
-- Create a separate schema for payment-related tables.
CREATE SCHEMA IF NOT EXISTS payment;

-- Stores the main payment record.
CREATE TABLE payment.payments (
                                  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                  merchant_id UUID NOT NULL,

                                  amount_minor BIGINT NOT NULL,
                                  currency VARCHAR(3) NOT NULL,

                                  status VARCHAR(30) NOT NULL,

                                  order_ref VARCHAR(255),
                                  bank_ref VARCHAR(255),
                                  failure_code VARCHAR(100),

                                  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                  version BIGINT NOT NULL DEFAULT 0,

                                  CONSTRAINT fk_payment_merchant
                                      FOREIGN KEY (merchant_id)
                                          REFERENCES merchant.merchants(id)
                                          ON DELETE RESTRICT,

                                  CONSTRAINT chk_payment_amount
                                      CHECK (amount_minor > 0),

                                  CONSTRAINT chk_payment_currency
                                      CHECK (currency ~ '^[A-Z]{3}$'),

    CONSTRAINT chk_payment_status
        CHECK (status IN (
            'CREATED',
            'RISK_REVIEW',
            'RISK_BLOCKED',
            'AUTHORIZED',
            'CAPTURED',
            'FAILED',
            'UNKNOWN',
            'REJECTED',
            'VOIDED',
            'PARTIALLY_REFUNDED',
            'REFUNDED'
        ))
);


-- Stores idempotency information for payment requests.
CREATE TABLE payment.idempotency_keys (
                                          id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                          merchant_id UUID NOT NULL,
                                          idem_key VARCHAR(255) NOT NULL,
                                          request_hash VARCHAR(64) NOT NULL,

                                          status VARCHAR(20) NOT NULL,

                                          response_code INTEGER,
                                          response_body JSONB,

                                          payment_id UUID,
                                          expires_at TIMESTAMPTZ NOT NULL,

                                          CONSTRAINT fk_idempotency_merchant
                                              FOREIGN KEY (merchant_id)
                                                  REFERENCES merchant.merchants(id)
                                                  ON DELETE RESTRICT,

                                          CONSTRAINT fk_idempotency_payment
                                              FOREIGN KEY (payment_id)
                                                  REFERENCES payment.payments(id)
                                                  ON DELETE RESTRICT,

                                          CONSTRAINT uq_merchant_idem_key
                                              UNIQUE (merchant_id, idem_key),


                                          CONSTRAINT chk_idempotency_status
                                              CHECK (status IN ('IN_PROGRESS', 'DONE')),

                                          CONSTRAINT chk_idempotency_response
                                              CHECK (
                                                  (
                                                      status = 'IN_PROGRESS'
                                                          AND response_code IS NULL
                                                          AND response_body IS NULL
                                                      )
                                                      OR
                                                  (
                                                      status = 'DONE'
                                                          AND response_code IS NOT NULL
                                                          AND response_body IS NOT NULL
                                                      )
                                                  )

);


-- Maintains the history of payment status transitions.
CREATE TABLE payment.payment_events (
                                        id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                        payment_id UUID NOT NULL,

                                        from_status VARCHAR(30),
                                        to_status VARCHAR(30) NOT NULL,

                                        reason VARCHAR(255) NOT NULL,
                                        actor VARCHAR(100) NOT NULL,

                                        created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                        CONSTRAINT fk_payment_event_payment
                                            FOREIGN KEY (payment_id)
                                                REFERENCES payment.payments(id)
                                                ON DELETE RESTRICT
);
-- Speeds up merchant payment history queries.
CREATE INDEX idx_payments_merchant_created
    ON payment.payments (merchant_id, created_at DESC);

-- Speeds up payment event history queries.
CREATE INDEX idx_payment_events_payment_created
    ON payment.payment_events (payment_id, created_at);

-- Speeds up lookup of payments associated with an idempotency record.
CREATE INDEX idx_idempotency_payment
    ON payment.idempotency_keys (payment_id);