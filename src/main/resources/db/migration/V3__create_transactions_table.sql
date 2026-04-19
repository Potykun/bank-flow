CREATE TABLE transactions (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_account_id UUID REFERENCES accounts(id),
    target_account_id UUID REFERENCES accounts(id),
    amount            NUMERIC(19,4) NOT NULL,
    currency          VARCHAR(10)   NOT NULL,
    type              VARCHAR(50)   NOT NULL,
    status            VARCHAR(50)   NOT NULL DEFAULT 'COMPLETED',
    description       VARCHAR(500),
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);
