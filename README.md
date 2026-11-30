# RAG x NetOps (`netops-platform`)

A simulated Network Operations (NetOps) incident detection, per-VLAN RAG triage, engineer notification, and closed-loop vector knowledge-base platform—powered by Spring Boot, PostgreSQL (`pgvector`), Ollama (`deepseek-r1:1.5b` + `nomic-embed-text`), and a Model Context Protocol (MCP) server.

---

## Architecture Overview

| Component | Path | Purpose |
| :--- | :--- | :--- |
| **Auth Server** | `netops-platform/auth-server` | OAuth2 Authorization Server (`:9000`) issuing RS256 JWTs for supervisors (`supervisorId`, `vlanId` claims) and `client_credentials` service tokens, exposing `/oauth2/jwks`. |
| **API Gateway** | `netops-platform/gateway` | Spring Cloud Gateway (`:8000`) enforcing edge JWT validation and routing `/api/auth/**`, `/oauth2/**`, `/api/incidents/**`, `/api/admin/**`, `/api/health/**`, and `/api/simulator/**`. |
| **NetOps Backend** | `netops-platform/netops-backend` | Core Spring Boot service (`:8080`) with `NetworkMonitorScheduler`, `NetopsSimulatorService`, `RagIncidentService` (per-VLAN `pgvector` search + Ollama), `SnsNotificationService` (FCM + local simulator fallback), and `ResilienceQueueService`. |
| **NetOps MCP Server** | `netops-platform/netops-mcp-server` | JSON-RPC 2.0 MCP server over `stdio` exposing 8 tools for simulated telemetry, syslog, per-VLAN vector search, engineer messaging, status updates, and resolution vectorization. |
| **Desktop & Mobile Apps** | `netops-platform/netops-desktop`, `netops-platform/netops-mobile` | React Native Windows NOC console and Android supervisor app (silent FCM trigger -> authenticated pull -> resolution submission). |
| **Observability** | `netops-platform/monitoring` | Prometheus (`:9090`) + Grafana (`:3000`) scraping `/actuator/prometheus`. |

---

## NetOps Simulator API (`/api/simulator/**`)

Simulates industry-standard NetOps telemetry (SNMP interface counters, ICMP/Blackbox probes, RFC-5424 syslog) across an 8-node mesh (`node-1..4` in `VLAN 10`, `node-5..8` in `VLAN 20`):

- `GET /api/simulator/nodes` — Current simulated health of all 8 nodes.
- `GET /api/simulator/devices/{hostname}/interfaces` — SNMP-style interface counters (`ifOperStatus`, `rxMbps`, `txMbps`, `ifInErrors`, `ifOutDiscards`, `crcErrors`).
- `GET /api/simulator/devices/{hostname}/probes` — ICMP probe metrics (`reachable`, `rttMs`, `jitterMs`, `packetLossPct`).
- `GET /api/simulator/vlans/{vlanNumber}/syslog` — Recent RFC-5424 syslog lines for the VLAN.
- `POST /api/simulator/nodes/{hostname}/heartbeat` — Ingests a node heartbeat.
- `POST /api/simulator/scenarios/{scenario}?hostname=...` — Injects a fault scenario:
  - `packet-loss-spike` (`node-2`, VLAN 10, `PACKET_LOSS`)
  - `core-link-flap` (`node-1`, VLAN 10, `LINK_INACTIVITY`)
  - `latency-degradation` (`node-5`, VLAN 20, `LATENCY_SPIKE`)
  - `novel-stp-loop` (`node-6`, VLAN 20, `LINK_INACTIVITY` — unseen pattern for novel-incident vectorization demo)
  - `node-down` (`node-3`, VLAN 10, `NODE_INACTIVITY`)
  - `recover-all` — Restores all nodes to healthy state.

---

## MCP Server Toolchain (`netops-mcp-server`)

[server.py](netops-platform/netops-mcp-server/server.py) implements the MCP JSON-RPC 2.0 protocol (`initialize`, `tools/list`, `tools/call`) and supports both **Standalone Simulator Mode** (`NETOPS_SIMULATOR_STANDALONE=1`, default) and **Live Gateway Mode** (`NETOPS_SIMULATOR_STANDALONE=0`):

1. `get_simulated_device_telemetry(hostname)`
2. `get_vlan_syslog(vlan_number)`
3. `trigger_simulated_incident(scenario, hostname?)`
4. `list_open_incidents()`
5. `search_similar_vlan_incidents(query, vlan_number, threshold?, top_k?)` — Returns `matched` and `novelIncident` flags strictly scoped to `vlan_number`.
6. `send_engineer_message(vlan_number, incident_id, message_text, severity?)`
7. `update_incident_status(incident_id, status)`
8. `resolve_and_vectorize_incident(incident_id, resolution_notes, root_cause_confirmed)` — Marks the incident `RESOLVED` and generates a new vector for future RAG retrieval.

---

## Running the Project

### Option A: Standalone MCP + Simulator (No Docker Required)
```bash
# Run automated MCP + RAG + simulator tests
python -m pytest netops-platform/netops-mcp-server/test_mcp_server.py -v

# Start the MCP stdio server
python netops-platform/netops-mcp-server/server.py
```

### Option B: Full Docker Compose Stack
1. Create secrets in `netops-platform/secrets/` (`db_password.txt`, `jwt_signing_key.txt`, and optionally `firebase_service_account.json` — `netops-backend` falls back to simulated push delivery if omitted).
2. Start the stack:
   ```bash
   cd netops-platform
   docker compose up --build
   ```
3. Pull the Ollama models on first run:
   ```bash
   docker exec netops-ollama ollama pull deepseek-r1:1.5b
   docker exec netops-ollama ollama pull nomic-embed-text
   ```
4. Seeded local demo supervisors (password `netops123`): `alice` (VLAN 10) and `bob` (VLAN 20).

---

## Dry-Run & Verification Results

### Environment & Tooling
- **OS / Runtimes**: Windows 11, Java 26 (`jdk-26`), Python 3.13.5, Node v24.15.0.
- **Installed Software**: Portable Apache Maven 3.9.9 (winget had no `Apache.Maven` package match, so the official binary archive was extracted to the session scratch tools directory).
- **Updated Dependencies for JDK 26**: Added `lombok` `1.18.42` + explicit `maven-compiler-plugin` `annotationProcessorPaths` in `auth-server/pom.xml` and `netops-backend/pom.xml`, plus `spring-boot-starter-validation` in `auth-server/pom.xml` and `new OAuth2AuthorizationServerConfigurer()` for Spring Authorization Server 1.3.2 compatibility.

### Build & Test Outcomes

| Check | Command | Result |
| :--- | :--- | :--- |
| **Gateway Compile** | `mvn -f netops-platform\gateway\pom.xml test-compile -q` | **PASS** (exit code `0`) |
| **Auth Server Compile** | `mvn -f netops-platform\auth-server\pom.xml test-compile -q` | **PASS** (exit code `0`) |
| **NetOps Backend Compile** | `mvn -f netops-platform\netops-backend\pom.xml test-compile -q` | **PASS** (exit code `0`) |
| **MCP Server & Simulator Tests** | `python -m pytest netops-platform\netops-mcp-server\test_mcp_server.py -v` | **PASS** (`4 passed in 0.17s`) |
| **Live MCP `stdio` Dry Run** | Piped `initialize`, `packet-loss-spike`, `novel-stp-loop`, `search_similar_vlan_incidents`, `resolve_and_vectorize_incident` into `server.py` | **PASS** (exit code `0`, returned incident IDs, `novelIncident: true`, and generated `vectorDocId`) |

### Reported Failures / Environment Limitations
- **Full Runtime of Java Services (`auth-server`, `netops-backend`) Not Executed**: Docker, PostgreSQL (`pgvector`), and Ollama are not installed in this environment, so `auth-server` and `netops-backend` could not be booted against a live database/LLM container; they were verified through full Maven compilation (`test-compile`), while end-to-end runtime behavior was dry-run via the standalone `netops-mcp-server` simulator.
