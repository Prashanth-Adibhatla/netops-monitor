package com.netops.backend.service;

import com.netops.backend.entity.Incident;
import com.netops.backend.entity.NetworkNode;
import com.netops.backend.repository.NetworkNodeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Industry-style NetOps telemetry simulator (LibreNMS / SNMP / Blackbox / Syslog).
 * Keeps healthy nodes' heartbeats fresh and injects realistic fault scenarios so
 * the RAG + MCP pipeline can be demonstrated end-to-end without physical hardware.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NetopsSimulatorService {

    private final NetworkNodeRepository nodeRepository;
    private final IncidentService incidentService;

    private final Map<String, Map<String, Object>> simulatedTelemetry = new ConcurrentHashMap<>();
    private final Map<Integer, List<Map<String, Object>>> vlanSyslogs = new ConcurrentHashMap<>();

    @Transactional
    public void refreshHealthyHeartbeats() {
        List<NetworkNode> nodes = nodeRepository.findAll();
        Instant now = Instant.now();
        for (NetworkNode node : nodes) {
            Map<String, Object> state = simulatedTelemetry.computeIfAbsent(
                    node.getHostname(),
                    h -> defaultHealthyTelemetry(node)
            );
            boolean reachable = Boolean.TRUE.equals(state.get("reachable"));
            if (reachable) {
                node.setLastHeartbeat(now);
                if (node.getStatus() == NetworkNode.NodeStatus.DOWN) {
                    node.setStatus(NetworkNode.NodeStatus.UP);
                }
                nodeRepository.save(node);
            }
        }
    }

    @Transactional
    public void recordHeartbeat(String hostname) {
        NetworkNode node = nodeRepository.findByHostname(hostname)
                .orElseThrow(() -> new NoSuchElementException("Node not found: " + hostname));
        node.setLastHeartbeat(Instant.now());
        node.setStatus(NetworkNode.NodeStatus.UP);
        nodeRepository.save(node);

        Map<String, Object> state = simulatedTelemetry.computeIfAbsent(hostname, h -> defaultHealthyTelemetry(node));
        state.put("reachable", true);
        state.put("ifOperStatus", "UP");
        state.put("packetLossPct", 0.0);
        state.put("rttMs", 2.4);
        state.put("lastProbeAt", Instant.now().toString());
    }

    public List<Map<String, Object>> listSimulatedNodes() {
        return nodeRepository.findAll().stream()
                .map(node -> {
                    Map<String, Object> state = new LinkedHashMap<>(
                            simulatedTelemetry.computeIfAbsent(node.getHostname(), h -> defaultHealthyTelemetry(node))
                    );
                    state.put("hostname", node.getHostname());
                    state.put("ipAddress", node.getIpAddress());
                    state.put("vlanNumber", node.getVlan().getVlanNumber());
                    state.put("dbStatus", node.getStatus().name());
                    return state;
                })
                .toList();
    }

    public Map<String, Object> getDeviceInterfaces(String hostname) {
        NetworkNode node = nodeRepository.findByHostname(hostname)
                .orElseThrow(() -> new NoSuchElementException("Node not found: " + hostname));
        Map<String, Object> state = simulatedTelemetry.computeIfAbsent(hostname, h -> defaultHealthyTelemetry(node));

        return Map.of(
                "hostname", node.getHostname(),
                "ipAddress", node.getIpAddress(),
                "vlanNumber", node.getVlan().getVlanNumber(),
                "snmpVersion", "v2c",
                "interfaces", List.of(Map.of(
                        "ifName", "GigabitEthernet0/1",
                        "ifOperStatus", state.get("ifOperStatus"),
                        "rxMbps", state.get("rxMbps"),
                        "txMbps", state.get("txMbps"),
                        "ifInErrors", state.get("ifInErrors"),
                        "ifOutDiscards", state.get("ifOutDiscards"),
                        "crcErrors", state.get("crcErrors")
                ))
        );
    }

    public Map<String, Object> getDeviceProbes(String hostname) {
        NetworkNode node = nodeRepository.findByHostname(hostname)
                .orElseThrow(() -> new NoSuchElementException("Node not found: " + hostname));
        Map<String, Object> state = simulatedTelemetry.computeIfAbsent(hostname, h -> defaultHealthyTelemetry(node));

        return Map.of(
                "hostname", node.getHostname(),
                "targetIp", node.getIpAddress(),
                "vlanNumber", node.getVlan().getVlanNumber(),
                "probeType", "ICMP_ECHO",
                "reachable", state.get("reachable"),
                "rttMs", state.get("rttMs"),
                "jitterMs", state.get("jitterMs"),
                "packetLossPct", state.get("packetLossPct"),
                "lastProbeAt", state.get("lastProbeAt")
        );
    }

    public List<Map<String, Object>> getVlanSyslog(Integer vlanNumber) {
        return vlanSyslogs.getOrDefault(vlanNumber, List.of());
    }

    @Transactional
    public Map<String, Object> triggerScenario(String scenario, String targetHostname) {
        String key = scenario.toLowerCase(Locale.ROOT);
        if ("recover-all".equals(key)) {
            for (NetworkNode node : nodeRepository.findAll()) {
                simulatedTelemetry.put(node.getHostname(), defaultHealthyTelemetry(node));
                node.setStatus(NetworkNode.NodeStatus.UP);
                node.setLastHeartbeat(Instant.now());
                nodeRepository.save(node);
                appendSyslog(node.getVlan().getVlanNumber(), "INFO", "%NETOPS-6-RECOVERED",
                        "Node " + node.getHostname() + " interfaces and probes restored to nominal state");
            }
            return Map.of("scenario", "recover-all", "status", "ALL_NODES_HEALTHY");
        }

        String defaultHost = switch (key) {
            case "packet-loss-spike" -> "node-2";
            case "core-link-flap" -> "node-1";
            case "latency-degradation" -> "node-5";
            case "novel-stp-loop" -> "node-6";
            case "node-down" -> "node-3";
            default -> throw new IllegalArgumentException("Unknown scenario: " + scenario);
        };

        String hostname = (targetHostname != null && !targetHostname.isBlank()) ? targetHostname : defaultHost;
        NetworkNode node = nodeRepository.findByHostname(hostname)
                .orElseThrow(() -> new NoSuchElementException("Node not found: " + hostname));

        Map<String, Object> state = simulatedTelemetry.computeIfAbsent(hostname, h -> defaultHealthyTelemetry(node));
        Integer vlan = node.getVlan().getVlanNumber();

        Incident.IncidentType type;
        Incident.Severity severity;
        String mnemonic;
        String syslogMsg;

        switch (key) {
            case "packet-loss-spike" -> {
                state.put("packetLossPct", 34.5);
                state.put("crcErrors", 1482);
                state.put("ifInErrors", 1520);
                state.put("rttMs", 68.4);
                node.setStatus(NetworkNode.NodeStatus.DEGRADED);
                type = Incident.IncidentType.PACKET_LOSS;
                severity = Incident.Severity.HIGH;
                mnemonic = "%IF-4-CRC_ERRORS";
                syslogMsg = "GigabitEthernet0/1 on " + hostname + " experiencing 34.5% packet loss and 1482 CRC errors (bad SFP/patch cable)";
            }
            case "core-link-flap" -> {
                state.put("ifOperStatus", "DOWN");
                state.put("ifOutDiscards", 412);
                node.setStatus(NetworkNode.NodeStatus.DEGRADED);
                type = Incident.IncidentType.LINK_INACTIVITY;
                severity = Incident.Severity.CRITICAL;
                mnemonic = "%BGP-5-ADJCHANGE";
                syslogMsg = "Interface GigabitEthernet0/1 on " + hostname + " changed state to DOWN; BGP neighbor adjacency reset";
            }
            case "latency-degradation" -> {
                state.put("rttMs", 420.0);
                state.put("jitterMs", 88.5);
                node.setStatus(NetworkNode.NodeStatus.DEGRADED);
                type = Incident.IncidentType.LATENCY_SPIKE;
                severity = Incident.Severity.MEDIUM;
                mnemonic = "%QOS-4-CONGESTION";
                syslogMsg = "RTT latency spiked to 420ms (jitter 88.5ms) on " + hostname + " egress queue";
            }
            case "novel-stp-loop" -> {
                state.put("ifOperStatus", "BLOCKED");
                state.put("ifOutDiscards", 9200);
                state.put("packetLossPct", 62.0);
                node.setStatus(NetworkNode.NodeStatus.DEGRADED);
                type = Incident.IncidentType.LINK_INACTIVITY;
                severity = Incident.Severity.CRITICAL;
                mnemonic = "%SPANTREE-2-LOOPGUARD_BLOCK";
                syslogMsg = "Loop Guard blocked GigabitEthernet0/1 on " + hostname + " (VLAN " + vlan + "): superior BPDU missing";
            }
            case "node-down" -> {
                state.put("reachable", false);
                state.put("ifOperStatus", "DOWN");
                state.put("packetLossPct", 100.0);
                node.setStatus(NetworkNode.NodeStatus.DOWN);
                type = Incident.IncidentType.NODE_INACTIVITY;
                severity = Incident.Severity.CRITICAL;
                mnemonic = "%NODE-1-UNREACHABLE";
                syslogMsg = "ICMP probe timeout for " + hostname + " (" + node.getIpAddress() + ")";
            }
            default -> throw new IllegalArgumentException("Unknown scenario: " + scenario);
        }

        state.put("lastProbeAt", Instant.now().toString());
        nodeRepository.save(node);
        appendSyslog(vlan, severity.name(), mnemonic, syslogMsg);

        String diagnostics = String.format(
                "scenario=%s | mnemonic=%s | rttMs=%s | packetLossPct=%s | crcErrors=%s | msg=%s",
                key, mnemonic, state.get("rttMs"), state.get("packetLossPct"), state.get("crcErrors"), syslogMsg
        );

        Incident incident = incidentService.raiseIncident(node, type, severity, diagnostics);
        log.info("Simulator triggered scenario '{}' -> incident {} on {} (VLAN {})",
                key, incident.getId(), hostname, vlan);

        return Map.of(
                "scenario", key,
                "incidentId", incident.getId(),
                "hostname", hostname,
                "vlanNumber", vlan,
                "type", type.name(),
                "severity", severity.name(),
                "status", incident.getStatus().name()
        );
    }

    private void appendSyslog(Integer vlanNumber, String severity, String mnemonic, String message) {
        List<Map<String, Object>> logs = vlanSyslogs.computeIfAbsent(vlanNumber, k -> new CopyOnWriteArrayList<>());
        logs.add(0, Map.of(
                "timestamp", Instant.now().toString(),
                "vlanNumber", vlanNumber,
                "severity", severity,
                "mnemonic", mnemonic,
                "message", message
        ));
        if (logs.size() > 50) {
            logs.remove(logs.size() - 1);
        }
    }

    private Map<String, Object> defaultHealthyTelemetry(NetworkNode node) {
        Map<String, Object> m = new ConcurrentHashMap<>();
        m.put("reachable", true);
        m.put("ifOperStatus", "UP");
        m.put("rxMbps", 142.5);
        m.put("txMbps", 118.2);
        m.put("ifInErrors", 0);
        m.put("ifOutDiscards", 0);
        m.put("crcErrors", 0);
        m.put("rttMs", 2.1);
        m.put("jitterMs", 0.3);
        m.put("packetLossPct", 0.0);
        m.put("lastProbeAt", Instant.now().toString());
        return m;
    }
}
