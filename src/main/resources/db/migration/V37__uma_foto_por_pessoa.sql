-- V37 — Uma foto por pessoa do video do trend (pedido do fundador, 20/12/2026: "na dupla, uma foto em cada rosto").
--
-- Ate aqui um CHARACTER_REPLACE trocava UMA pessoa (generation_jobs.target_person_id + photo_asset_id). Agora o cliente pode
-- dar uma foto a cada pessoa do video (max. 4, limite do H3 Max): quem fica sem foto fica como no original.
-- `generation_jobs.photo_asset_id` / `target_person_id` continuam a guardar o PRIMEIRO par (nada do que ja le estas colunas muda);
-- esta tabela guarda TODOS os pares (incluindo o primeiro). Serve para: (1) saber que foto vai para que pessoa e (2) a limpeza
-- RGPD de uploads nao apagar do storage uma foto que um job em curso ainda vai buscar.
CREATE TABLE job_person_photos (
    job_id         uuid NOT NULL REFERENCES generation_jobs (id) ON DELETE CASCADE,
    person_id      uuid NOT NULL REFERENCES template_people (id),
    photo_asset_id uuid NOT NULL REFERENCES assets (id),
    PRIMARY KEY (job_id, person_id)
);
CREATE INDEX job_person_photos_asset_idx ON job_person_photos (photo_asset_id);
