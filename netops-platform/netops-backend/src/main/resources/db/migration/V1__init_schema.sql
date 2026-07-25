-- Enable pgvector extension for RAG knowledge base retrieval
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE vlans (
    id BIGSERIAL PRIMARY KEY,
    vlan_number INTEGER NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    description TEXT
);

CREATE TABLE supervisors (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    phone_number VARCHAR(50),
    fcm_token VARCHAR(500),
    vlan_id BIGINT NOT NULL REFERENCES vlans(id),
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL
);

CREATE TABLE nodes (
    id BIGSERIAL PRIMARY KEY,
    hostname VARCHAR(255) NOT NULL UNIQUE,
    ip_address VARCHAR(45) NOT NULL,
    gns3_node_id VARCHAR(100),
    vlan_id BIGINT NOT NULL REFERENCES vlans(id),
    status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN',
    last_heartbeat TIMESTAMPTZ
);

CREATE TABLE incidents (
    id BIGSERIAL PRIMARY KEY,
    node_id BIGINT NOT NULL REFERENCES nodes(id),
    vlan_id BIGINT NOT NULL REFERENCES vlans(id),
    type VARCHAR(30) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    detected_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    raw_diagnostics TEXT
);

CREATE TABLE sns_messages (
    id BIGSERIAL PRIMARY KEY,
    incident_id BIGINT NOT NULL REFERENCES incidents(id),
    supervisor_id BIGINT NOT NULL REFERENCES supervisors(id),
    rag_narrative TEXT,
    structured_details TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL,
    delivered_at TIMESTAMPTZ,
    read_at TIMESTAMPTZ,
    acknowledged_at TIMESTAMPTZ
);

CREATE TABLE resolved_incidents (
    id BIGSERIAL PRIMARY KEY,
    original_incident_id BIGINT NOT NULL REFERENCES incidents(id),
    node_hostname VARCHAR(255) NOT NULL,
    vlan_number INTEGER NOT NULL,
    resolution_notes TEXT NOT NULL,
    root_cause_confirmed TEXT,
    resolved_by BIGINT NOT NULL REFERENCES supervisors(id),
    resolved_at TIMESTAMPTZ NOT NULL,
    vector_doc_id VARCHAR(100)
);

CREATE INDEX idx_incidents_status ON incidents(status);
CREATE INDEX idx_incidents_vlan ON incidents(vlan_id);
CREATE INDEX idx_nodes_last_heartbeat ON nodes(last_heartbeat);
CREATE INDEX idx_sns_messages_supervisor ON sns_messages(supervisor_id);
CREATE INDEX idx_resolved_vlan_number ON resolved_incidents(vlan_number);

-- Seed 8-node mesh + VLANs matching the GNS3 topology
INSERT INTO vlans (vlan_number, name, description) VALUES
    (10, 'VLAN-10-CORE', 'Core mesh segment A'),
    (20, 'VLAN-20-EDGE', 'Edge mesh segment B');

INSERT INTO nodes (hostname, ip_address, vlan_id, status, last_heartbeat) VALUES
    ('node-1', '10.0.10.1', 1, 'UP', now()),
    ('node-2', '10.0.10.2', 1, 'UP', now()),
    ('node-3', '10.0.10.3', 1, 'UP', now()),
    ('node-4', '10.0.10.4', 1, 'UP', now()),
    ('node-5', '10.0.20.1', 2, 'UP', now()),
    ('node-6', '10.0.20.2', 2, 'UP', now()),
    ('node-7', '10.0.20.3', 2, 'UP', now()),
    ('node-8', '10.0.20.4', 2, 'UP', now());
