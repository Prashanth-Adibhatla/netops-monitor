# NetOps MCP Server (`netops-mcp-server`)

Model Context Protocol (MCP) server exposing simulated industry-style NetOps telemetry, per-VLAN vector search, engineer messaging, and closed-loop incident resolution/vectorization.

## Exposed MCP Tools

- `get_simulated_device_telemetry(hostname)` — SNMP interface counters + ICMP probe metrics.
- `get_vlan_syslog(vlan_number)` — Recent RFC-5424 syslog lines for a VLAN.
- `trigger_simulated_incident(scenario, hostname?)` — Injects `packet-loss-spike`, `core-link-flap`, `latency-degradation`, `novel-stp-loop`, `node-down`, or `recover-all`.
- `list_open_incidents()` — Lists active incidents.
- `search_similar_vlan_incidents(query, vlan_number, threshold?, top_k?)` — Per-VLAN vector similarity search with explicit `novelIncident` flag.
- `send_engineer_message(vlan_number, incident_id, message_text, severity?)` — Dispatches notification to the VLAN's responsible engineer.
- `update_incident_status(incident_id, status)` — Updates incident lifecycle state (`OPEN`, `NOTIFIED`, `ACKNOWLEDGED`, `RESOLVED`).
- `resolve_and_vectorize_incident(incident_id, resolution_notes, root_cause_confirmed)` — Resolves the incident and indexes a new vector for future RAG retrieval.

## Running

- **Standalone Simulator Mode** (default, no Docker required):
  ```bash
  python server.py
  ```
- **Connected to Live Gateway**:
  ```bash
  NETOPS_SIMULATOR_STANDALONE=0 NETOPS_GATEWAY_URL=http://localhost:8000 python server.py
  ```
