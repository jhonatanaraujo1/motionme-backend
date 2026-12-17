-- V18: invariantes de dinheiro IMPOSTAS PELO BANCO (defesa em profundidade).
-- Mesmo que a app seja comprometida (bug, SQL injection, credencial roubada da role de runtime), o Postgres recusa:
--   * saldo da wallet que nao bata com a soma do ledger;
--   * moedas (PURCHASE) sem um pagamento PAID do mesmo utilizador, com as mesmas moedas e a chave canonica;
--   * estorno (REFUND) sem job FAILED cobrado e debitado antes;
--   * credito manual positivo (ADJUSTMENT) por qualquer role que nao seja a DONA (humano);
--   * adulterar valor/moedas/dono de um pagamento, ou voltar atras no estado (REFUNDED -> PAID, FAILED -> PAID...).
-- A role dona (migracao, uso humano) so e isenta onde o comentario diz.

CREATE FUNCTION is_schema_owner() RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT current_user = pg_get_userbyid(c.relowner) FROM pg_class c WHERE c.oid = 'ledger_entries'::regclass
$$;

-- 1) wallets: o saldo e sempre a soma do ledger -----------------------------------------------------------------
CREATE FUNCTION wallet_guard() RETURNS trigger AS $$
DECLARE ledger_sum bigint;
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.user_id <> OLD.user_id THEN
        RAISE EXCEPTION 'wallet owner is immutable';
    END IF;
    SELECT COALESCE(SUM(amount), 0) INTO ledger_sum FROM ledger_entries WHERE user_id = NEW.user_id;
    IF NEW.balance <> ledger_sum THEN
        RAISE EXCEPTION 'wallet balance % does not match ledger sum %', NEW.balance, ledger_sum;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER wallet_matches_ledger
    BEFORE INSERT OR UPDATE ON wallets
    FOR EACH ROW EXECUTE FUNCTION wallet_guard();

-- 2) ledger: cada entrada tem de ser justificada por um facto real -----------------------------------------------
CREATE FUNCTION ledger_guard() RETURNS trigger AS $$
DECLARE
    w bigint;
    pay RECORD;
    job RECORD;
BEGIN
    SELECT balance INTO w FROM wallets WHERE user_id = NEW.user_id;
    IF w IS NULL THEN RAISE EXCEPTION 'ledger entry for a user without wallet'; END IF;
    IF NEW.balance_after <> w + NEW.amount THEN
        RAISE EXCEPTION 'ledger balance_after % inconsistent with wallet % + amount %', NEW.balance_after, w, NEW.amount;
    END IF;

    IF NEW.kind = 'PURCHASE' THEN
        SELECT user_id, coins, status INTO pay FROM payments WHERE id::text = NEW.ref_id;
        IF NEW.ref_type IS DISTINCT FROM 'PAYMENT' OR pay.user_id IS NULL OR pay.user_id <> NEW.user_id
           OR pay.status <> 'PAID' OR pay.coins <> NEW.amount OR NEW.idempotency_key <> 'purchase:' || NEW.ref_id THEN
            RAISE EXCEPTION 'PURCHASE without a matching PAID payment';
        END IF;

    ELSIF NEW.kind = 'REFUND' THEN
        SELECT user_id, coins_charged, status INTO job FROM generation_jobs WHERE id::text = NEW.ref_id;
        IF NEW.ref_type IS DISTINCT FROM 'JOB' OR job.user_id IS NULL OR job.user_id <> NEW.user_id
           OR job.status <> 'FAILED' OR job.coins_charged <> NEW.amount
           OR NEW.idempotency_key <> 'job:' || NEW.ref_id || ':refund'
           OR NOT EXISTS (SELECT 1 FROM ledger_entries d WHERE d.idempotency_key = 'job:' || NEW.ref_id || ':debit'
                          AND d.user_id = NEW.user_id AND d.kind = 'DEBIT' AND -d.amount = NEW.amount) THEN
            RAISE EXCEPTION 'REFUND without a matching FAILED job that was debited';
        END IF;

    ELSIF NEW.kind = 'ADJUSTMENT' AND NOT is_schema_owner() THEN
        -- Runtime so pode RETIRAR moedas, e so por reembolso/disputa confirmado. Credito manual = humano (role dona).
        SELECT user_id, status INTO pay FROM payments WHERE id::text = NEW.ref_id;
        IF NEW.amount > 0 OR NEW.ref_type IS DISTINCT FROM 'PAYMENT' OR pay.user_id IS NULL OR pay.user_id <> NEW.user_id
           OR pay.status NOT IN ('REFUNDED', 'DISPUTED') OR NEW.idempotency_key <> 'reversal:' || NEW.ref_id THEN
            RAISE EXCEPTION 'ADJUSTMENT not allowed for the application role';
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER ledger_entry_justified
    BEFORE INSERT ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION ledger_guard();

-- 3) payments: valores congelados e maquina de estados so para a frente ------------------------------------------
CREATE FUNCTION payment_guard() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'CREATED' OR NEW.paid_at IS NOT NULL THEN
            RAISE EXCEPTION 'a payment is born CREATED';
        END IF;
        RETURN NEW;
    END IF;

    IF NEW.user_id <> OLD.user_id OR NEW.package_id <> OLD.package_id OR NEW.coins <> OLD.coins
       OR NEW.amount_cents <> OLD.amount_cents OR NEW.currency <> OLD.currency
       OR NEW.withdrawal_waiver_at IS DISTINCT FROM OLD.withdrawal_waiver_at THEN
        RAISE EXCEPTION 'payment terms are frozen';
    END IF;
    IF OLD.stripe_session_id IS NOT NULL AND NEW.stripe_session_id IS DISTINCT FROM OLD.stripe_session_id THEN
        RAISE EXCEPTION 'stripe session of a payment is immutable';
    END IF;
    IF OLD.stripe_payment_intent_id IS NOT NULL AND NEW.stripe_payment_intent_id IS DISTINCT FROM OLD.stripe_payment_intent_id THEN
        RAISE EXCEPTION 'stripe payment intent of a payment is immutable';
    END IF;

    IF NEW.status <> OLD.status AND NOT is_schema_owner() THEN
        IF NOT ((OLD.status = 'CREATED' AND NEW.status IN ('PAID', 'FAILED', 'MISMATCH'))
             OR (OLD.status = 'PAID' AND NEW.status IN ('REFUNDED', 'DISPUTED'))) THEN
            RAISE EXCEPTION 'illegal payment transition % -> %', OLD.status, NEW.status;
        END IF;
    END IF;
    IF NEW.status = 'PAID' AND NEW.paid_at IS NULL THEN
        RAISE EXCEPTION 'PAID requires paid_at';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER payment_state_machine
    BEFORE INSERT OR UPDATE ON payments
    FOR EACH ROW EXECUTE FUNCTION payment_guard();

-- 4) generation_jobs: o que foi cobrado nao muda; estado final e final ---------------------------------------------
CREATE FUNCTION job_guard() RETURNS trigger AS $$
BEGIN
    IF NEW.user_id <> OLD.user_id OR NEW.coins_charged <> OLD.coins_charged THEN
        RAISE EXCEPTION 'job owner and charged coins are immutable';
    END IF;
    IF OLD.status IN ('FAILED', 'SUCCEEDED') AND NEW.status <> OLD.status AND NOT is_schema_owner() THEN
        RAISE EXCEPTION 'job in final state % cannot change', OLD.status;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER job_state_machine
    BEFORE UPDATE ON generation_jobs
    FOR EACH ROW EXECUTE FUNCTION job_guard();
