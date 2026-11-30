-- Ensure pgvector knowledge base table exists with 768-dim embeddings (nomic-embed-text)
CREATE TABLE IF NOT EXISTS incident_knowledge_base (
    id UUID PRIMARY KEY,
    content TEXT,
    metadata JSONB,
    embedding vector(768)
);

CREATE INDEX IF NOT EXISTS idx_incident_kb_embedding
    ON incident_knowledge_base USING hnsw (embedding vector_cosine_ops);

-- Seed default VLAN supervisors for local/simulator runs (password: "netops123")
-- {noop} is supported by Spring Security's DelegatingPasswordEncoder for local demo seeding;
-- production/admin-created users use {bcrypt}.
INSERT INTO supervisors (name, email, phone_number, vlan_id, username, password_hash)
SELECT 'Alice (VLAN-10 Core)', 'alice@netops.local', '+1-555-0110', v.id, 'alice', '{noop}netops123'
FROM vlans v WHERE v.vlan_number = 10
ON CONFLICT (username) DO NOTHING;

INSERT INTO supervisors (name, email, phone_number, vlan_id, username, password_hash)
SELECT 'Bob (VLAN-20 Edge)', 'bob@netops.local', '+1-555-0120', v.id, 'bob', '{noop}netops123'
FROM vlans v WHERE v.vlan_number = 20
ON CONFLICT (username) DO NOTHING;
