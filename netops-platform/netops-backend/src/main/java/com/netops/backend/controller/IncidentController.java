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

@RestController
@RequestMapping("/api/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentService incidentService;

    /** Desktop NOC console - list of currently open incidents across the mesh */
    @GetMapping("/open")
    public ResponseEntity<List<Incident>> getOpenIncidents() {
        return ResponseEntity.ok(incidentService.getOpenIncidents());
    }

    /** Android app - full notification history for the logged-in supervisor (incident feed) */
    @GetMapping("/sns-message/mine")
    public ResponseEntity<List<IncidentDetailDto>> getMyMessages(@AuthenticationPrincipal Jwt jwt) {
        Long supervisorId = jwt.getClaim("supervisorId");
        return ResponseEntity.ok(incidentService.getMessagesForSupervisor(supervisorId));
    }

    /**
     * Android app - authenticated pull of full incident content after receiving
     * a silent FCM trigger. Supervisor identity comes from the validated JWT, not
     * a client-supplied parameter, so a supervisor can only ever pull their own
     * assigned incidents.
     */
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

    /**
     * Android app - resolution report submission. This is the closed feedback loop
     * that grows the RAG knowledge base.
     */
    @PostMapping("/resolve")
    public ResponseEntity<ResolvedIncident> resolveIncident(
            @Valid @RequestBody ResolutionReportRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        Long supervisorId = jwt.getClaim("supervisorId");
        ResolvedIncident resolved = incidentService.resolveIncident(request, supervisorId);
        return ResponseEntity.ok(resolved);
    }
}
