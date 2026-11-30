"""
NetOps RAG & Incident-Response MCP Server (JSON-RPC 2.0 over stdio).

Connects to the netops-platform Gateway (:8000) when NETOPS_GATEWAY_URL is reachable,
or runs in standalone simulator mode (NETOPS_SIMULATOR_STANDALONE=1) for local
demonstrations and automated testing without Docker.
"""

from __future__ import annotations

import json
import math
import os
import re
import sys
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any

import httpx


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def _tokenize(text: str) -> dict[str, float]:
    """Lightweight deterministic bag-of-words TF vector for standalone mode."""
    tokens = re.findall(r"[a-z0-9_]+", text.lower())
    vec: dict[str, float] = {}
    for tok in tokens:
        vec[tok] = vec.get(tok, 0.0) + 1.0
    norm = math.sqrt(sum(v * v for v in vec.values())) or 1.0
    return {k: v / norm for k, v in vec.items()}


def _cosine(a: dict[str, float], b: dict[str, float]) -> float:
    if len(a) > len(b):
        a, b = b, a
    return sum(v * b.get(k, 0.0) for k, v in a.items())


@dataclass
class StandaloneSimulatorState:
    """In-memory industry-style NetOps simulator + per-VLAN vector store."""

    nodes: dict[str, dict[str, Any]] = field(default_factory=dict)
    supervisors: dict[int, dict[str, Any]] = field(default_factory=dict)
    incidents: dict[int, dict[str, Any]] = field(default_factory=dict)
    messages: list[dict[str, Any]] = field(default_factory=list)
    syslogs: dict[int, list[dict[str, Any]]] = field(default_factory=dict)
    vectors: list[dict[str, Any]] = field(default_factory=list)
    next_incident_id: int = 1
    next_message_id: int = 1

    def __post_init__(self) -> None:
        if not self.nodes:
            for i in range(1, 5):
                self.nodes[f"node-{i}"] = self._healthy_node(f"node-{i}", f"10.0.10.{i}", 10)
            for i in range(5, 9):
                self.nodes[f"node-{i}"] = self._healthy_node(f"node-{i}", f"10.0.20.{i - 4}", 20)

        if not self.supervisors:
            self.supervisors = {
                10: {"id": 1, "name": "Alice (VLAN-10 Core)", "username": "alice", "vlanNumber": 10},
                20: {"id": 2, "name": "Bob (VLAN-20 Edge)", "username": "bob", "vlanNumber": 20},
            }

        if not self.vectors:
            # Seed one known historical resolution in VLAN 10
            seed_text = (
                "Node: node-2 | VLAN: 10 | Type: PACKET_LOSS | "
                "Resolution: Replace degraded SFP transceiver on GigabitEthernet0/1 and clear CRC counters | "
                "Confirmed root cause: Faulty SFP optic causing CRC errors and 30%+ packet loss"
            )
            self.vectors.append(
                {
                    "id": str(uuid.uuid4()),
                    "vlanNumber": 10,
                    "nodeHostname": "node-2",
                    "content": seed_text,
                    "embedding": _tokenize(seed_text),
                }
            )

    @staticmethod
    def _healthy_node(hostname: str, ip: str, vlan: int) -> dict[str, Any]:
        return {
            "hostname": hostname,
            "ipAddress": ip,
            "vlanNumber": vlan,
            "reachable": True,
            "ifOperStatus": "UP",
            "rxMbps": 142.5,
            "txMbps": 118.2,
            "ifInErrors": 0,
            "ifOutDiscards": 0,
            "crcErrors": 0,
            "rttMs": 2.1,
            "jitterMs": 0.3,
            "packetLossPct": 0.0,
            "lastProbeAt": _now_iso(),
        }


class NetopsMcpToolbox:
    """Implements all NetOps MCP tools against either live Gateway or Standalone Simulator."""

    def __init__(
        self,
        gateway_url: str | None = None,
        standalone: bool | None = None,
        token: str | None = None,
    ) -> None:
        self.gateway_url = (gateway_url or os.getenv("NETOPS_GATEWAY_URL", "http://localhost:8000")).rstrip("/")
        if standalone is None:
            standalone = os.getenv("NETOPS_SIMULATOR_STANDALONE", "1") == "1"
        self.standalone = standalone
        self.token = token or os.getenv("NETOPS_JWT_TOKEN")
        self.state = StandaloneSimulatorState()

    def _headers(self) -> dict[str, str]:
        headers = {"Content-Type": "application/json"}
        if self.token:
            headers["Authorization"] = f"Bearer {self.token}"
        return headers

    def get_simulated_device_telemetry(self, hostname: str) -> dict[str, Any]:
        if not self.standalone:
            with httpx.Client(timeout=10.0) as client:
                ifaces = client.get(
                    f"{self.gateway_url}/api/simulator/devices/{hostname}/interfaces",
                    headers=self._headers(),
                )
                ifaces.raise_for_status()
                probes = client.get(
                    f"{self.gateway_url}/api/simulator/devices/{hostname}/probes",
                    headers=self._headers(),
                )
                probes.raise_for_status()
                return {"interfaces": ifaces.json(), "probes": probes.json()}

        node = self.state.nodes.get(hostname)
        if not node:
            raise ValueError(f"Unknown node: {hostname}")
        return {
            "interfaces": {
                "hostname": hostname,
                "ipAddress": node["ipAddress"],
                "vlanNumber": node["vlanNumber"],
                "snmpVersion": "v2c",
                "interfaces": [
                    {
                        "ifName": "GigabitEthernet0/1",
                        "ifOperStatus": node["ifOperStatus"],
                        "rxMbps": node["rxMbps"],
                        "txMbps": node["txMbps"],
                        "ifInErrors": node["ifInErrors"],
                        "ifOutDiscards": node["ifOutDiscards"],
                        "crcErrors": node["crcErrors"],
                    }
                ],
            },
            "probes": {
                "hostname": hostname,
                "targetIp": node["ipAddress"],
                "vlanNumber": node["vlanNumber"],
                "probeType": "ICMP_ECHO",
                "reachable": node["reachable"],
                "rttMs": node["rttMs"],
                "jitterMs": node["jitterMs"],
                "packetLossPct": node["packetLossPct"],
                "lastProbeAt": node["lastProbeAt"],
            },
        }

    def get_vlan_syslog(self, vlan_number: int) -> list[dict[str, Any]]:
        if not self.standalone:
            with httpx.Client(timeout=10.0) as client:
                resp = client.get(
                    f"{self.gateway_url}/api/simulator/vlans/{vlan_number}/syslog",
                    headers=self._headers(),
                )
                resp.raise_for_status()
                return resp.json()
        return self.state.syslogs.get(vlan_number, [])

    def trigger_simulated_incident(self, scenario: str, hostname: str | None = None) -> dict[str, Any]:
        if not self.standalone:
            with httpx.Client(timeout=10.0) as client:
                params = {"hostname": hostname} if hostname else {}
                resp = client.post(
                    f"{self.gateway_url}/api/simulator/scenarios/{scenario}",
                    params=params,
                    headers=self._headers(),
                )
                resp.raise_for_status()
                return resp.json()

        key = scenario.lower()
        if key == "recover-all":
            for h, n in self.state.nodes.items():
                self.state.nodes[h] = self.state._healthy_node(h, n["ipAddress"], n["vlanNumber"])
            return {"scenario": "recover-all", "status": "ALL_NODES_HEALTHY"}

        defaults = {
            "packet-loss-spike": ("node-2", "PACKET_LOSS", "HIGH", "%IF-4-CRC_ERRORS"),
            "core-link-flap": ("node-1", "LINK_INACTIVITY", "CRITICAL", "%BGP-5-ADJCHANGE"),
            "latency-degradation": ("node-5", "LATENCY_SPIKE", "MEDIUM", "%QOS-4-CONGESTION"),
            "novel-stp-loop": ("node-6", "LINK_INACTIVITY", "CRITICAL", "%SPANTREE-2-LOOPGUARD_BLOCK"),
            "node-down": ("node-3", "NODE_INACTIVITY", "CRITICAL", "%NODE-1-UNREACHABLE"),
        }
        if key not in defaults:
            raise ValueError(f"Unknown scenario: {scenario}")

        default_host, inc_type, severity, mnemonic = defaults[key]
        target = hostname or default_host
        node = self.state.nodes.get(target)
        if not node:
            raise ValueError(f"Unknown node: {target}")

        if key == "packet-loss-spike":
            node.update({"packetLossPct": 34.5, "crcErrors": 1482, "ifInErrors": 1520, "rttMs": 68.4})
            msg = f"GigabitEthernet0/1 on {target} experiencing 34.5% packet loss and 1482 CRC errors"
        elif key == "core-link-flap":
            node.update({"ifOperStatus": "DOWN", "ifOutDiscards": 412})
            msg = f"Interface GigabitEthernet0/1 on {target} changed state to DOWN; BGP neighbor adjacency reset"
        elif key == "latency-degradation":
            node.update({"rttMs": 420.0, "jitterMs": 88.5})
            msg = f"RTT latency spiked to 420ms on {target} egress queue"
        elif key == "novel-stp-loop":
            node.update({"ifOperStatus": "BLOCKED", "ifOutDiscards": 9200, "packetLossPct": 62.0})
            msg = f"Loop Guard blocked GigabitEthernet0/1 on {target}: superior BPDU missing"
        else:
            node.update({"reachable": False, "ifOperStatus": "DOWN", "packetLossPct": 100.0})
            msg = f"ICMP probe timeout for {target}"

        node["lastProbeAt"] = _now_iso()
        vlan = node["vlanNumber"]
        self.state.syslogs.setdefault(vlan, []).insert(
            0, {"timestamp": _now_iso(), "vlanNumber": vlan, "severity": severity, "mnemonic": mnemonic, "message": msg}
        )

        inc_id = self.state.next_incident_id
        self.state.next_incident_id += 1
        incident = {
            "id": inc_id,
            "hostname": target,
            "vlanNumber": vlan,
            "type": inc_type,
            "severity": severity,
            "status": "OPEN",
            "detectedAt": _now_iso(),
            "rawDiagnostics": f"scenario={key} | mnemonic={mnemonic} | msg={msg}",
        }
        self.state.incidents[inc_id] = incident
        return incident

    def list_open_incidents(self) -> list[dict[str, Any]]:
        if not self.standalone:
            with httpx.Client(timeout=10.0) as client:
                resp = client.get(f"{self.gateway_url}/api/incidents/open", headers=self._headers())
                resp.raise_for_status()
                return resp.json()
        return [i for i in self.state.incidents.values() if i["status"] != "RESOLVED"]

    def search_similar_vlan_incidents(
        self, query: str, vlan_number: int, threshold: float = 0.25, top_k: int = 4
    ) -> dict[str, Any]:
        q_vec = _tokenize(query)
        scored = []
        for doc in self.state.vectors:
            if doc["vlanNumber"] != vlan_number:
                continue
            score = _cosine(q_vec, doc["embedding"])
            if score >= threshold:
                scored.append({"id": doc["id"], "score": round(score, 4), "content": doc["content"]})

        scored.sort(key=lambda x: x["score"], reverse=True)
        matches = scored[:top_k]
        return {
            "vlanNumber": vlan_number,
            "matched": len(matches) > 0,
            "novelIncident": len(matches) == 0,
            "matchCount": len(matches),
            "matches": matches,
        }

    def send_engineer_message(
        self, vlan_number: int, incident_id: int, message_text: str, severity: str = "HIGH"
    ) -> dict[str, Any]:
        supervisor = self.state.supervisors.get(vlan_number)
        if not supervisor:
            raise ValueError(f"No network engineer assigned to VLAN {vlan_number}")

        msg_id = self.state.next_message_id
        self.state.next_message_id += 1
        record = {
            "snsMessageId": msg_id,
            "incidentId": incident_id,
            "vlanNumber": vlan_number,
            "supervisor": supervisor["username"],
            "severity": severity,
            "body": message_text,
            "status": "DELIVERED",
            "deliveredAt": _now_iso(),
        }
        self.state.messages.append(record)
        if incident_id in self.state.incidents and self.state.incidents[incident_id]["status"] == "OPEN":
            self.state.incidents[incident_id]["status"] = "NOTIFIED"
        return record

    def update_incident_status(self, incident_id: int, status: str) -> dict[str, Any]:
        normalized = status.upper()
        if not self.standalone:
            with httpx.Client(timeout=10.0) as client:
                resp = client.patch(
                    f"{self.gateway_url}/api/incidents/{incident_id}/status",
                    json={"status": normalized},
                    headers=self._headers(),
                )
                resp.raise_for_status()
                return resp.json()

        inc = self.state.incidents.get(incident_id)
        if not inc:
            raise ValueError(f"Incident not found: {incident_id}")
        inc["status"] = normalized
        return {"incidentId": incident_id, "status": normalized}

    def resolve_and_vectorize_incident(
        self, incident_id: int, resolution_notes: str, root_cause_confirmed: str
    ) -> dict[str, Any]:
        if not self.standalone:
            with httpx.Client(timeout=10.0) as client:
                resp = client.post(
                    f"{self.gateway_url}/api/incidents/resolve",
                    json={
                        "incidentId": incident_id,
                        "resolutionNotes": resolution_notes,
                        "rootCauseConfirmed": root_cause_confirmed,
                    },
                    headers=self._headers(),
                )
                resp.raise_for_status()
                return resp.json()

        inc = self.state.incidents.get(incident_id)
        if not inc:
            raise ValueError(f"Incident not found: {incident_id}")

        inc["status"] = "RESOLVED"
        doc_id = str(uuid.uuid4())
        content = (
            f"Node: {inc['hostname']} | VLAN: {inc['vlanNumber']} | Type: {inc['type']} | "
            f"Resolution: {resolution_notes} | Confirmed root cause: {root_cause_confirmed}"
        )
        self.state.vectors.append(
            {
                "id": doc_id,
                "vlanNumber": inc["vlanNumber"],
                "nodeHostname": inc["hostname"],
                "content": content,
                "embedding": _tokenize(content),
            }
        )
        return {
            "incidentId": incident_id,
            "vlanNumber": inc["vlanNumber"],
            "status": "RESOLVED",
            "vectorDocId": doc_id,
        }


TOOLS_SCHEMA = [
    {
        "name": "get_simulated_device_telemetry",
        "description": "Fetch SNMP interface counters and ICMP probe metrics for a network node.",
        "inputSchema": {
            "type": "object",
            "properties": {"hostname": {"type": "string"}},
            "required": ["hostname"],
        },
    },
    {
        "name": "get_vlan_syslog",
        "description": "Fetch recent RFC-5424 syslog lines for a VLAN.",
        "inputSchema": {
            "type": "object",
            "properties": {"vlan_number": {"type": "integer"}},
            "required": ["vlan_number"],
        },
    },
    {
        "name": "trigger_simulated_incident",
        "description": "Inject a NetOps fault scenario (packet-loss-spike, core-link-flap, latency-degradation, novel-stp-loop, node-down, recover-all).",
        "inputSchema": {
            "type": "object",
            "properties": {
                "scenario": {"type": "string"},
                "hostname": {"type": "string"},
            },
            "required": ["scenario"],
        },
    },
    {
        "name": "list_open_incidents",
        "description": "List all currently active (non-resolved) network incidents.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "search_similar_vlan_incidents",
        "description": "Search the per-VLAN vector knowledge base for similar past incidents.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "query": {"type": "string"},
                "vlan_number": {"type": "integer"},
                "threshold": {"type": "number"},
                "top_k": {"type": "integer"},
            },
            "required": ["query", "vlan_number"],
        },
    },
    {
        "name": "send_engineer_message",
        "description": "Send an incident notification/remediation message to the responsible VLAN network engineer.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "vlan_number": {"type": "integer"},
                "incident_id": {"type": "integer"},
                "message_text": {"type": "string"},
                "severity": {"type": "string"},
            },
            "required": ["vlan_number", "incident_id", "message_text"],
        },
    },
    {
        "name": "update_incident_status",
        "description": "Update an incident status (OPEN, NOTIFIED, ACKNOWLEDGED, RESOLVED).",
        "inputSchema": {
            "type": "object",
            "properties": {
                "incident_id": {"type": "integer"},
                "status": {"type": "string"},
            },
            "required": ["incident_id", "status"],
        },
    },
    {
        "name": "resolve_and_vectorize_incident",
        "description": "Mark an incident RESOLVED and generate a new vector in the VLAN knowledge base.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "incident_id": {"type": "integer"},
                "resolution_notes": {"type": "string"},
                "root_cause_confirmed": {"type": "string"},
            },
            "required": ["incident_id", "resolution_notes", "root_cause_confirmed"],
        },
    },
]


def handle_jsonrpc(request: dict[str, Any], toolbox: NetopsMcpToolbox) -> dict[str, Any] | None:
    req_id = request.get("id")
    method = request.get("method")
    params = request.get("params") or {}

    if method == "notifications/initialized":
        return None

    if method == "initialize":
        return {
            "jsonrpc": "2.0",
            "id": req_id,
            "result": {
                "protocolVersion": "2024-11-05",
                "capabilities": {"tools": {}},
                "serverInfo": {"name": "netops-mcp-server", "version": "1.0.0"},
            },
        }

    if method == "tools/list":
        return {"jsonrpc": "2.0", "id": req_id, "result": {"tools": TOOLS_SCHEMA}}

    if method == "tools/call":
        name = params.get("name")
        args = params.get("arguments") or {}
        fn = getattr(toolbox, name, None)
        if fn is None or name.startswith("_"):
            return {
                "jsonrpc": "2.0",
                "id": req_id,
                "error": {"code": -32601, "message": f"Unknown tool: {name}"},
            }
        try:
            result = fn(**args)
            return {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {"content": [{"type": "text", "text": json.dumps(result, indent=2)}]},
            }
        except Exception as exc:
            return {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {
                    "isError": True,
                    "content": [{"type": "text", "text": f"Tool error: {exc}"}],
                },
            }

    return {
        "jsonrpc": "2.0",
        "id": req_id,
        "error": {"code": -32601, "message": f"Method not found: {method}"},
    }


def main() -> None:
    toolbox = NetopsMcpToolbox()
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        req = json.loads(line)
        resp = handle_jsonrpc(req, toolbox)
        if resp is not None:
            sys.stdout.write(json.dumps(resp) + "\n")
            sys.stdout.flush()


if __name__ == "__main__":
    main()
