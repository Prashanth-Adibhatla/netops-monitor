package com.netops.backend.controller;

import com.netops.backend.service.NetopsSimulatorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Industry-style NetOps Simulator API (LibreNMS / SNMP / Blackbox / Syslog).
 * Used by the MCP Server to inspect simulated telemetry and by demo scripts to
 * inject network fault scenarios.
 */
@RestController
@RequestMapping("/api/simulator")
@RequiredArgsConstructor
public class SimulatorController {

    private final NetopsSimulatorService simulatorService;

    @GetMapping("/nodes")
    public ResponseEntity<List<Map<String, Object>>> listNodes() {
        return ResponseEntity.ok(simulatorService.listSimulatedNodes());
    }

    @GetMapping("/devices/{hostname}/interfaces")
    public ResponseEntity<Map<String, Object>> getDeviceInterfaces(@PathVariable String hostname) {
        return ResponseEntity.ok(simulatorService.getDeviceInterfaces(hostname));
    }

    @GetMapping("/devices/{hostname}/probes")
    public ResponseEntity<Map<String, Object>> getDeviceProbes(@PathVariable String hostname) {
        return ResponseEntity.ok(simulatorService.getDeviceProbes(hostname));
    }

    @GetMapping("/vlans/{vlanNumber}/syslog")
    public ResponseEntity<List<Map<String, Object>>> getVlanSyslog(@PathVariable Integer vlanNumber) {
        return ResponseEntity.ok(simulatorService.getVlanSyslog(vlanNumber));
    }

    @PostMapping("/nodes/{hostname}/heartbeat")
    public ResponseEntity<Map<String, String>> recordHeartbeat(@PathVariable String hostname) {
        simulatorService.recordHeartbeat(hostname);
        return ResponseEntity.ok(Map.of("hostname", hostname, "status", "HEARTBEAT_RECORDED"));
    }

    @PostMapping("/scenarios/{scenario}")
    public ResponseEntity<Map<String, Object>> triggerScenario(
            @PathVariable String scenario,
            @RequestParam(required = false) String hostname) {
        return ResponseEntity.ok(simulatorService.triggerScenario(scenario, hostname));
    }
}
