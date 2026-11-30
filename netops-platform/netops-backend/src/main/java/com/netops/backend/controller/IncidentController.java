package com.netops.backend.controller;

import com.netops.backend.dto.IncidentDetailDto;
import com.netops.backend.dto.ResolutionReportRequest;
import com.netops.backend.entity.Incident;
import com.netops.backend.entity.ResolvedIncident;
import com.netops.backend.service.IncidentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentService incidentService;

    /** Desktop NOC console & MCP - list of currently active (non-resolved) incidents */
    @GetMapping("/open")
    public ResponseEntity<List<Map<String, Object>>> getOpenIncidents() {
        return ResponseEntity.ok(incidentService.getOpenIncidents());
    }

    /** Android app & MCP - notification history for the logged-in supervisor */
    @GetMapping("/sns-message/mine")
    public ResponseEntity<List<IncidentDetailDto>> getMyMessages(@AuthenticationPrincipal Jwt jwt) {
        Long supervisorId = jwt.getClaim("supervisorId");
        return ResponseEntity.ok(incidentService.getMessagesForSupervisor(supervisorId));
    }

    @GetMapping("/sns-message/{snsMessageId}")
    public ResponseEntity<IncidentDetailDto> getIncidentDetail(
            @PathVariable Long snsMessageId,
            @AuthenticationPrincipal Jwt jwt) {

        Long supervisorId = jwt.getClaim("supervisorId");
        IncidentDetailDto detail = incidentService.getIncidentDetailForSupervisor(snsMessageId, supervisorId);
        return ResponseEntity.ok(detail);
    }

    @PostMapping("/sns-message/{snsMessageId}/acknowledge")
    public ResponseEntity<Void> acknowledge(
            @PathVariable Long snsMessageId,
            @AuthenticationPrincipal Jwt jwt) {

        Long supervisorId = jwt.getClaim("supervisorId");
        incidentService.acknowledgeIncident(snsMessageId, supervisorId);
        return ResponseEntity.ok().build();
    }

    /** MCP / NOC status update endpoint */
    @PatchMapping("/{incidentId}/status")
    public ResponseEntity<Map<String, Object>> updateStatus(
            @PathVariable Long incidentId,
            @RequestBody Map<String, String> body) {
        Incident.IncidentStatus status = Incident.IncidentStatus.valueOf(body.get("status").toUpperCase());
        Incident updated = incidentService.updateIncidentStatus(incidentId, status);
        return ResponseEntity.ok(Map.of(
                "incidentId", updated.getId(),
                "status", updated.getStatus().name()
        ));
    }

    @PostMapping("/resolve")
    public ResponseEntity<Map<String, Object>> resolveIncident(
            @Valid @RequestBody ResolutionReportRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        Long supervisorId = jwt.getClaim("supervisorId");
        ResolvedIncident resolved = incidentService.resolveIncident(request, supervisorId);
        return ResponseEntity.ok(Map.of(
                "resolvedIncidentId", resolved.getId(),
                "incidentId", resolved.getOriginalIncident().getId(),
                "vlanNumber", resolved.getVlanNumber(),
                "vectorDocId", resolved.getVectorDocId() == null ? "" : resolved.getVectorDocId()
        ));
    }
}
