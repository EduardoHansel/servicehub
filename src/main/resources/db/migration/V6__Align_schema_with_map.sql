-- Alinhamento do schema ao Mapa de Construção (Seção 3)

-- 1. Tabela users: is_active NOT NULL
UPDATE users SET is_active = TRUE WHERE is_active IS NULL;
ALTER TABLE users ALTER COLUMN is_active SET NOT NULL;
ALTER TABLE users ALTER COLUMN is_active SET DEFAULT TRUE;

-- 2. Tabela services: updated_at, is_active NOT NULL, ON DELETE RESTRICT e CHECKs em price e category
ALTER TABLE services ADD COLUMN updated_at TIMESTAMP DEFAULT NOW();
UPDATE services SET updated_at = COALESCE(created_at, NOW()) WHERE updated_at IS NULL;

UPDATE services SET is_active = TRUE WHERE is_active IS NULL;
ALTER TABLE services ALTER COLUMN is_active SET NOT NULL;
ALTER TABLE services ALTER COLUMN is_active SET DEFAULT TRUE;

-- Troca ON DELETE CASCADE por ON DELETE RESTRICT em services.provider_id
ALTER TABLE services DROP CONSTRAINT IF EXISTS services_provider_id_fkey;
ALTER TABLE services
    ADD CONSTRAINT services_provider_id_fkey
    FOREIGN KEY (provider_id) REFERENCES users(id) ON DELETE RESTRICT;

ALTER TABLE services
    ADD CONSTRAINT chk_services_price CHECK (price > 0);

ALTER TABLE services
    ADD CONSTRAINT chk_services_category CHECK (category IN (
        'ELETRICA',
        'HIDRAULICA',
        'LIMPEZA',
        'JARDINAGEM',
        'PINTURA',
        'MARCENARIA',
        'REFORMAS',
        'MANUTENCAO',
        'CLIMATIZACAO',
        'CHAVEIRO',
        'DEDETIZACAO',
        'TI_SUPORTE',
        'DESIGN',
        'MARKETING',
        'FOTOGRAFIA',
        'AULAS',
        'SAUDE',
        'ESTETICA',
        'TRANSPORTE',
        'EVENTOS',
        'OUTROS'
    ));

-- 3. Tabela service_requests: ON DELETE RESTRICT explícito e CHECK em total_price
ALTER TABLE service_requests DROP CONSTRAINT IF EXISTS service_requests_service_id_fkey;
ALTER TABLE service_requests
    ADD CONSTRAINT service_requests_service_id_fkey
    FOREIGN KEY (service_id) REFERENCES services(id) ON DELETE RESTRICT;

ALTER TABLE service_requests DROP CONSTRAINT IF EXISTS service_requests_client_id_fkey;
ALTER TABLE service_requests
    ADD CONSTRAINT service_requests_client_id_fkey
    FOREIGN KEY (client_id) REFERENCES users(id) ON DELETE RESTRICT;

ALTER TABLE service_requests
    ADD CONSTRAINT chk_service_requests_total_price CHECK (total_price > 0);

CREATE INDEX IF NOT EXISTS idx_service_requests_service ON service_requests(service_id);
CREATE INDEX IF NOT EXISTS idx_service_requests_client ON service_requests(client_id);
CREATE INDEX IF NOT EXISTS idx_service_requests_status ON service_requests(status);

-- 4. Tabela reviews: ON DELETE RESTRICT explícito
ALTER TABLE reviews DROP CONSTRAINT IF EXISTS reviews_request_id_fkey;
ALTER TABLE reviews
    ADD CONSTRAINT reviews_request_id_fkey
    FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE RESTRICT;

ALTER TABLE reviews DROP CONSTRAINT IF EXISTS reviews_reviewer_id_fkey;
ALTER TABLE reviews
    ADD CONSTRAINT reviews_reviewer_id_fkey
    FOREIGN KEY (reviewer_id) REFERENCES users(id) ON DELETE RESTRICT;

CREATE INDEX IF NOT EXISTS idx_reviews_reviewer ON reviews(reviewer_id);
