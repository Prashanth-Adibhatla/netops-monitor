package com.netops.backend.service;

import com.netops.backend.dto.IncidentDetailDto;
import com.netops.backend.dto.RagGenerationResult;
import com.netops.backend.dto.ResolutionReportRequest;
import com.netops.backend.entity.*;
import com.netops.backend.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;

@Slf4j
@Service
@RequiredArgsConstructor
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final SnsMessageRepository snsMessageRepository;
    private final SupervisorRepository supervisorRepository;
    private final ResolvedIncidentRepository resolvedIncidentRepository;

    private final RagIncidentService ragIncidentService;
    private final SnsNotificationService snsNotificationService;
    private final KnowledgeBaseIndexingService knowledgeBaseIndexingService;
    private final ResilienceQueueService resilienceQueueService;

    /**
     * Entry point called by the scheduler (or any other detector) when an
     * inactivity/degradation event is observed.
     */
    @Transactional
    public Incident raiseIncident(NetworkNode node, Incident.IncidentType type,
                                   Incident.Severity severity, String rawDiagnostics) {

        Incident incident = Incident.builder()
                .node(node)
                .vlan(node.getVlan())
                .type(type)
                .severity(severity)
                .detectedAt(Instant.now())
                .status(Incident.IncidentStatus.OPEN)
                .rawDiagnostics(rawDiagnostics)
                .build();

        incident = incidentRepository.save(incident);
        log.info("Incident {} raised for node {} (VLAN {})", incident.getId(), node.getHostname(), node.getVlan().getVlanNumber());

        dispatchNotification(incident);

        return incident;
    }

    private void dispatchNotification(Incident incident) {
        // Resolve responsible supervisor for this VLAN from PostgreSQL
        Supervisor supervisor = supervisorRepository.findByVlan_VlanNumber(incident.getVlan().getVlanNumber())
                .orElseThrow(() -> new NoSuchElementException(
                        "No supervisor assigned to VLAN " + incident.getVlan().getVlanNumber()));

        // Attempt RAG narrative generation - gracefully degrades if unreachable
        RagGenerationResult ragResult = ragIncidentService.generateIncidentNarrative(incident);

        String structuredDetails = buildStructuredDetails(incident);

        SnsMessage message = SnsMessage.builder()
                .incident(incident)
                .supervisor(supervisor)
                .ragNarrative(ragResult.isAvailable() ? ragResult.getNarrative() : null)
                .structuredDetails(structuredDetails)
                .status(SnsMessage.DeliveryStatus.PENDING)
                .createdAt(Instant.now())
                .build();

        message = snsMessageRepository.save(message);

        try {
            snsNotificationService.dispatch(message);
            incident.setStatus(Incident.IncidentStatus.NOTIFIED);
            incidentRepository.save(incident);
        } catch (Exception ex) {
            // PostgreSQL/SNS unreachable path: queue locally, alert desktop frontend
            log.error("SNS dispatch failed for message {}: {}", message.getId(), ex.getMessage());
            resilienceQueueService.enqueueForRetry(message);
        }
    }

    /**
     * Deterministically built from Incident/Node/Vlan data - never touched by the LLM,
     * per the architecture decision to avoid hallucinated error codes/metrics.
     */
    public String buildStructuredDetails(Incident incident) {
        return """
                {
                  "incidentId": %d,
                  "node": "%s",
                  "vlan": %d,
                  "type": "%s",
                  "severity": "%s",
                  "detectedAt": "%s",
                  "rawDiagnostics": %s
                }
                """.formatted(
                incident.getId(),
                incident.getNode().getHostname(),
                incident.getVlan().getVlanNumber(),
                incident.getType(),
                incident.getSeverity(),
                incident.getDetectedAt(),
                incident.getRawDiagnostics()
        );
    }

    @Transactional(readOnly = true)
    public IncidentDetailDto getIncidentDetailForSupervisor(Long snsMessageId, Long requestingSupervisorId) {
        SnsMessage message = snsMessageRepository.findById(snsMessageId)
                .orElseThrow(() -> new NoSuchElementException("Message not found: " + snsMessageId));

        if (!message.getSupervisor().getId().equals(requestingSupervisorId)) {
            throw new SecurityException("Supervisor is not authorized to view this incident");
        }

        // Mark as read on first authenticated fetch
        if (message.getReadAt() == null) {
            message.setReadAt(Instant.now());
            message.setStatus(SnsMessage.DeliveryStatus.READ);
            snsMessageRepository.save(message);
        }

        Incident incident = message.getIncident();

        return IncidentDetailDto.builder()
                .incidentId(incident.getId())
                .snsMessageId(message.getId())
                .nodeHostname(incident.getNode().getHostname())
                .vlanNumber(incident.getVlan().getVlanNumber())
                .incidentType(incident.getType().name())
                .severity(incident.getSeverity().name())
                .detectedAt(incident.getDetectedAt().toString())
                .ragNarrative(message.getRagNarrative())
                .structuredDetails(message.getStructuredDetails())
                .status(message.getStatus().name())
                .build();
    }

    @Transactional
    public void acknowledgeIncident(Long snsMessageId, Long requestingSupervisorId) {
        SnsMessage message = snsMessageRepository.findById(snsMessageId)
                .orElseThrow(() -> new NoSuchElementException("Message not found: " + snsMessageId));

        if (!message.getSupervisor().getId().equals(requestingSupervisorId)) {
            throw new SecurityException("Supervisor is not authorized to acknowledge this incident");
        }

        message.setAcknowledgedAt(Instant.now());
        message.setStatus(SnsMessage.DeliveryStatus.ACKNOWLEDGED);
        snsMessageRepository.save(message);

        Incident incident = message.getIncident();
        incident.setStatus(Incident.IncidentStatus.ACKNOWLEDGED);
        incidentRepository.save(incident);
    }

    /**
     * Called when a supervisor submits a resolution report from the Android app.
     * Feeds the closed-loop RAG knowledge base.
     */
    @Transactional
    public ResolvedIncident resolveIncident(ResolutionReportRequest request, Long resolvingSupervisorId) {
        Incident incident = incidentRepository.findById(request.getIncidentId())
                .orElseThrow(() -> new NoSuchElementException("Incident not found: " + request.getIncidentId()));

        Supervisor supervisor = supervisorRepository.findById(resolvingSupervisorId)
                .orElseThrow(() -> new NoSuchElementException("Supervisor not found: " + resolvingSupervisorId));

        incident.setStatus(Incident.IncidentStatus.RESOLVED);
        incidentRepository.save(incident);

        ResolvedIncident resolved = ResolvedIncident.builder()
                .originalIncident(incident)
                .nodeHostname(incident.getNode().getHostname())
                .vlanNumber(incident.getVlan().getVlanNumber())
                .resolutionNotes(request.getResolutionNotes())
                .rootCauseConfirmed(request.getRootCauseConfirmed())
                .resolvedBy(supervisor)
                .resolvedAt(Instant.now())
                .build();

        resolved = resolvedIncidentRepository.save(resolved);

        // Feed the RAG knowledge base
        knowledgeBaseIndexingService.indexResolvedIncident(resolved);

        return resolved;
    }

    @Transactional(readOnly = true)
    public List<Incident> getOpenIncidents() {
        return incidentRepository.findByStatus(Incident.IncidentStatus.OPEN);
    }

    /**
     * Full notification history for the requesting supervisor - used by the
     * Android app's incident feed so the list survives app reinstalls/missed
     * pushes, not just live FCM triggers.
     */
    @Transactional(readOnly = true)
    public List<IncidentDetailDto> getMessagesForSupervisor(Long supervisorId) {
        return snsMessageRepository.findBySupervisorIdOrderByCreatedAtDesc(supervisorId).stream()
                .map(message -> IncidentDetailDto.builder()
                        .incidentId(message.getIncident().getId())
                        .snsMessageId(message.getId())
                        .nodeHostname(message.getIncident().getNode().getHostname())
                        .vlanNumber(message.getIncident().getVlan().getVlanNumber())
                        .incidentType(message.getIncident().getType().name())
                        .severity(message.getIncident().getSeverity().name())
                        .detectedAt(message.getIncident().getDetectedAt().toString())
                        .ragNarrative(message.getRagNarrative())
                        .structuredDetails(message.getStructuredDetails())
                        .status(message.getStatus().name())
                        .build())
                .toList();
    }
}
