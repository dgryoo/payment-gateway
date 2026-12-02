DROP TRIGGER enqueue_payment_event ON payment_event;
DROP FUNCTION enqueue_payment_event();

CREATE UNIQUE INDEX webhook_delivery_active_lease ON webhook_delivery(lease_token)
    WHERE lease_token IS NOT NULL;
