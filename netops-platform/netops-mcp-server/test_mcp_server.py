import json
from server import NetopsMcpToolbox, handle_jsonrpc


def test_mcp_initialize_and_tools_list():
    tb = NetopsMcpToolbox(standalone=True)
    init_resp = handle_jsonrpc({"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {}}, tb)
    assert init_resp["result"]["serverInfo"]["name"] == "netops-mcp-server"

    list_resp = handle_jsonrpc({"jsonrpc": "2.0", "id": 2, "method": "tools/list", "params": {}}, tb)
    tool_names = {t["name"] for t in list_resp["result"]["tools"]}
    assert {
        "get_simulated_device_telemetry",
        "get_vlan_syslog",
        "trigger_simulated_incident",
        "search_similar_vlan_incidents",
        "send_engineer_message",
        "update_incident_status",
        "resolve_and_vectorize_incident",
    }.issubset(tool_names)


def test_known_incident_matches_seeded_vlan10_vector():
    tb = NetopsMcpToolbox(standalone=True)
    inc = tb.trigger_simulated_incident("packet-loss-spike", "node-2")
    assert inc["vlanNumber"] == 10
    assert inc["type"] == "PACKET_LOSS"

    telemetry = tb.get_simulated_device_telemetry("node-2")
    assert telemetry["probes"]["packetLossPct"] == 34.5
    assert telemetry["interfaces"]["interfaces"][0]["crcErrors"] == 1482

    rag = tb.search_similar_vlan_incidents(
        f"{inc['type']} {inc['rawDiagnostics']}", vlan_number=10
    )
    assert rag["matched"] is True
    assert rag["novelIncident"] is False

    msg = tb.send_engineer_message(
        vlan_number=10,
        incident_id=inc["id"],
        message_text=f"Known fix: {rag['matches'][0]['content']}",
        severity=inc["severity"],
    )
    assert msg["supervisor"] == "alice"
    assert msg["status"] == "DELIVERED"


def test_novel_incident_generates_new_vector_for_future_match():
    tb = NetopsMcpToolbox(standalone=True)
    inc1 = tb.trigger_simulated_incident("novel-stp-loop", "node-6")
    assert inc1["vlanNumber"] == 20

    # First occurrence: novel in VLAN 20
    rag1 = tb.search_similar_vlan_incidents(
        "SPANTREE LOOPGUARD_BLOCK superior BPDU missing", vlan_number=20
    )
    assert rag1["matched"] is False
    assert rag1["novelIncident"] is True

    # Cross-VLAN isolation: VLAN 10 search must not leak into VLAN 20
    rag_vlan10 = tb.search_similar_vlan_incidents("CRC errors SFP", vlan_number=20)
    assert rag_vlan10["matched"] is False

    # Engineer acknowledges, resolves, and vectorizes
    tb.update_incident_status(inc1["id"], "ACKNOWLEDGED")
    res = tb.resolve_and_vectorize_incident(
        incident_id=inc1["id"],
        resolution_notes="Re-enabled STP BPDU guard on uplink port and cleared loop",
        root_cause_confirmed="Missing superior BPDU triggered Loop Guard block",
    )
    assert res["status"] == "RESOLVED"
    assert res["vectorDocId"]

    # Second occurrence: now recognized as a known incident in VLAN 20
    rag2 = tb.search_similar_vlan_incidents(
        "SPANTREE LOOPGUARD_BLOCK superior BPDU missing", vlan_number=20
    )
    assert rag2["matched"] is True
    assert rag2["novelIncident"] is False


def test_jsonrpc_tools_call_end_to_end():
    tb = NetopsMcpToolbox(standalone=True)
    resp = handle_jsonrpc(
        {
            "jsonrpc": "2.0",
            "id": 99,
            "method": "tools/call",
            "params": {
                "name": "trigger_simulated_incident",
                "arguments": {"scenario": "core-link-flap"},
            },
        },
        tb,
    )
    payload = json.loads(resp["result"]["content"][0]["text"])
    assert payload["hostname"] == "node-1"
    assert payload["type"] == "LINK_INACTIVITY"
