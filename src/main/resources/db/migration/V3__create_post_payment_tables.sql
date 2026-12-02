ALTER TABLE merchant DROP CONSTRAINT merchant_status_check;
ALTER TABLE merchant ADD CHECK (status IN ('ACTIVE','SUSPENDED'));
ALTER TABLE payment DROP CONSTRAINT payment_status_check;
ALTER TABLE payment ADD CHECK (status IN ('READY','APPROVING','UNKNOWN','APPROVED','DECLINED','PARTIALLY_CANCELED','CANCELED'));
ALTER TABLE payment ADD canceled_amount bigint NOT NULL DEFAULT 0 CHECK (canceled_amount BETWEEN 0 AND amount);
CREATE TABLE cancellation (
    id uuid PRIMARY KEY,
    payment_id uuid NOT NULL REFERENCES payment,
    merchant_id uuid NOT NULL REFERENCES merchant,
    request_key varchar(128) NOT NULL,
    mode text NOT NULL CHECK (mode IN ('FULL','PARTIAL')),
    amount bigint NOT NULL CHECK (amount > 0),
    status text NOT NULL CHECK (status IN ('PROCESSING','UNKNOWN','SUCCEEDED','REJECTED')),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(merchant_id,request_key)
);
CREATE UNIQUE INDEX one_pending_cancellation ON cancellation(payment_id) WHERE status IN ('PROCESSING','UNKNOWN');
CREATE INDEX pending_cancellation_age ON cancellation(updated_at) WHERE status IN ('PROCESSING','UNKNOWN');
CREATE TABLE mock_card_cancellation (
    reference uuid PRIMARY KEY,
    approval_reference uuid NOT NULL REFERENCES mock_card_approval(reference),
    amount bigint NOT NULL,
    outcome text NOT NULL,
    visible_at timestamptz NOT NULL
);
ALTER TABLE payment_event ADD event_id uuid NOT NULL DEFAULT gen_random_uuid() UNIQUE,
    ADD cancellation_id uuid REFERENCES cancellation,
    ADD amount_delta bigint NOT NULL DEFAULT 0;
UPDATE payment_event e SET amount_delta=p.amount FROM payment p WHERE p.id=e.payment_id AND e.status='APPROVED';

CREATE TABLE webhook_subscription (
    merchant_id uuid PRIMARY KEY REFERENCES merchant,
    url text NOT NULL
);
CREATE TABLE webhook_delivery (
    event_id uuid PRIMARY KEY REFERENCES payment_event(event_id),
    target_url text NOT NULL,
    payload text NOT NULL,
    state text NOT NULL DEFAULT 'PENDING',
    attempts int NOT NULL DEFAULT 0,
    next_attempt timestamptz NOT NULL DEFAULT now(),
    last_http_status int,
    lease_token uuid
);
CREATE INDEX webhook_due ON webhook_delivery(next_attempt) WHERE state IN ('PENDING','SENDING');
CREATE FUNCTION enqueue_payment_event() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status IN ('APPROVED','DECLINED','SUCCEEDED','REJECTED') THEN
        INSERT INTO webhook_delivery(event_id,target_url,payload)
        SELECT NEW.event_id,s.url,jsonb_build_object(
          'eventId',NEW.event_id,'sequence',NEW.sequence,'paymentId',NEW.payment_id,
          'cancellationId',NEW.cancellation_id,'occurredAt',NEW.occurred_at,
          'type',(CASE WHEN NEW.cancellation_id IS NULL THEN 'PAYMENT_' ELSE 'CANCELLATION_' END)||NEW.status,
          'amountDelta',NEW.amount_delta)::text
        FROM payment p JOIN webhook_subscription s ON s.merchant_id=p.merchant_id WHERE p.id=NEW.payment_id;
    END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER enqueue_payment_event AFTER INSERT ON payment_event FOR EACH ROW EXECUTE FUNCTION enqueue_payment_event();

CREATE TABLE fee_rule (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL REFERENCES merchant,
    rate numeric(9,8) NOT NULL CHECK(rate BETWEEN 0 AND 1),
    effective_from timestamptz NOT NULL,
    refund_fee boolean NOT NULL,
    UNIQUE(merchant_id,effective_from)
);
CREATE TABLE settlement (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL REFERENCES merchant,
    period_start timestamptz NOT NULL,
    period_end timestamptz NOT NULL CHECK(period_end>period_start),
    UNIQUE(merchant_id,period_start,period_end)
);
CREATE TABLE settlement_item (
    event_id uuid PRIMARY KEY REFERENCES payment_event(event_id),
    settlement_id uuid NOT NULL REFERENCES settlement,
    rule_id uuid NOT NULL REFERENCES fee_rule,
    gross bigint NOT NULL,
    fee bigint NOT NULL
);
CREATE INDEX settlement_items_by_close ON settlement_item(settlement_id,event_id);
