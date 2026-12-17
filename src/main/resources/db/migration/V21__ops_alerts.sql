-- Dedup de alertas operacionais (uma linha por tipo de alerta; cooldown atomico entre replicas).
CREATE TABLE ops_alerts (
    alert_key    varchar(80) PRIMARY KEY,
    last_sent_at timestamptz NOT NULL DEFAULT now()
);
