CREATE TABLE payment (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL REFERENCES merchant(id),
    create_key varchar(128) NOT NULL,
    amount bigint NOT NULL CHECK (amount BETWEEN 1 AND 100000000),
    status varchar(20) NOT NULL CHECK (status IN ('READY','APPROVING','UNKNOWN','APPROVED','DECLINED')),
    sequence bigint NOT NULL DEFAULT 1,
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (merchant_id, create_key)
);
CREATE INDEX payment_pending_idx ON payment(updated_at, id) WHERE status IN ('APPROVING','UNKNOWN');

CREATE TABLE payment_approval (
    payment_id uuid PRIMARY KEY REFERENCES payment(id),
    merchant_id uuid NOT NULL REFERENCES merchant(id),
    approval_key varchar(128) NOT NULL,
    token_digest char(64) NOT NULL,
    UNIQUE (merchant_id, approval_key)
);
CREATE TABLE payment_event (
    payment_id uuid NOT NULL REFERENCES payment(id),
    sequence bigint NOT NULL,
    status varchar(20) NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (payment_id, sequence)
);
CREATE TABLE mock_card_approval (
    reference uuid PRIMARY KEY,
    amount bigint NOT NULL,
    outcome varchar(20) NOT NULL CHECK (outcome IN ('APPROVED','DECLINED')),
    visible_at timestamptz NOT NULL
);
