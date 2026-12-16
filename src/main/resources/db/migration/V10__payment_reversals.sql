-- Reembolsos e disputas (chargebacks): o Stripe notifica; o app retira as moedas ainda nao gastas.
ALTER TABLE payments
    ADD COLUMN stripe_payment_intent_id varchar(255),
    ADD COLUMN reversed_at              timestamptz,
    ADD COLUMN clawback_coins           int NOT NULL DEFAULT 0,   -- moedas efetivamente retiradas
    ADD COLUMN shortfall_coins          int NOT NULL DEFAULT 0;   -- moedas ja gastas: perda a rever por humano
CREATE UNIQUE INDEX payments_pi_uq ON payments (stripe_payment_intent_id) WHERE stripe_payment_intent_id IS NOT NULL;

ALTER TABLE payments DROP CONSTRAINT payments_status_check;
ALTER TABLE payments ADD CONSTRAINT payments_status_check
    CHECK (status IN ('CREATED', 'PAID', 'FAILED', 'MISMATCH', 'REFUNDED', 'DISPUTED'));
