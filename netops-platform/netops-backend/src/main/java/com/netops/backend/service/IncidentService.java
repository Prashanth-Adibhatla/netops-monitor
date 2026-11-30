package com.netops.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private final ObjectMapper objectMapper;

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
        log.info("Incident {} raised for node {} (VLAN {})",
                incident.getId(), node.getHostname(), node.getVlan().getVlanNumber());

        dispatchNotification(incident);

        return incident;
    }

    private void dispatchNotification(Incident incident) {
        Integer vlanNumber = incident.getVlan().getVlanNumber();
        List<Supervisor> supervisors = supervisorRepository.findAllByVlan_VlanNumber(vlanNumber);
        if (supervisors.isEmpty()) {
            log.warn("No supervisor assigned to VLAN {} - incident {} remains OPEN without notification",
                    vlanNumber, incident.getId());
            return;
        }

        RagGenerationResult ragResult = ragIncidentService.generateIncidentNarrative(incident);
        String structuredDetails = buildStructuredDetails(incident, ragResult);

        boolean anyDispatched = false;
        for (Supervisor supervisor : supervisors) {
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
                anyDispatched = true;
            } catch (Exception ex) {
                log.error("SNS dispatch failed for message {}: {}", message.getId(), ex.getMessage());
                resilienceQueueService.enqueueForRetry(message);
            }
        }

        if (anyDispatched) {
            incident.setStatus(Incident.IncidentStatus.NOTIFIED);
            incidentRepository.save(incident);
        }
    }

    /**
     * Deterministically built from Incident/Node/Vlan data using Jackson so
     * rawDiagnostics is always validly escaped JSON.
     */
    public String buildStructuredDetails(Incident incident, RagGenerationResult ragResult) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("incidentId", incident.getId());
            payload.put("node", incident.getNode().getHostname());
            payload.put("vlan", incident.getVlan().getVlanNumber());
            payload.put("type", incident.getType().name());
            payload.put("severity", incident.getSeverity().name());
            payload.put("detectedAt", incident.getDetectedAt().toString());
            payload.put("novelIncident", ragResult != null && ragResult.isNovelIncident());
            payload.put("matchedHistoricalCount", ragResult != null ? ragResult.getMatchedIncidentCount() : 0);
            payload.put("rawDiagnostics", incident.getRawDiagnostics());
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(payload);
        } catch (Exception ex) {
            return "{\"incidentId\":" + incident.getId() + ",\"error\":\"serialization_failed\"}";
        }
    }

    @Transactional
    public IncidentDetailDto getIncidentDetailForSupervisor(Long snsMessageId, Long requestingSupervisorId) {
        SnsMessage message = snsMessageRepository.findById(snsMessageId)
                .orElseThrow(() -> new NoSuchElementException("Message not found: " + snsMessageId));

        if (!message.getSupervisor().getId().equals(requestingSupervisorId)) {
            throw new SecurityException("Supervisor is not authorized to view this incident");
        }

        if (message.getReadAt() == null) {
            message.setReadAt(Instant.now());
            message.setStatus(SnsMessage.DeliveryStatus.READ);
            snsMessageRepository.save(message);
        }

        return toDetailDto(message);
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

    @Transactional
    public Incident updateIncidentStatus(Long incidentId, Incident.IncidentStatus status) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new NoSuchElementException("Incident not found: " + incidentId));
        incident.setStatus(status);
        return incidentRepository.save(incident);
    }

    @Transactional
    public ResolvedIncident resolveIncident(ResolutionReportRequest request, Long resolvingSupervisorId) {
        Incident incident = incidentRepository.findById(request.getIncidentId())
                .orElseThrow(() -> new NoSuchElementException("Incident not found: " + request.getIncidentId()));

        Supervisor supervisor = supervisorRepository.findById(resolvingSupervisorId)
                .orElseThrow(() -> new NoSuchElementException("Supervisor not found: " + resolvingSupervisorId));

        if (!supervisor.getVlan().getId().equals(incident.getVlan().getId())) {
            throw new SecurityException("Supervisor is not assigned to VLAN " + incident.getVlan().getVlanNumber());
        }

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
        knowledgeBaseIndexingService.indexResolvedIncident(resolved);

        return resolved;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getOpenIncidents() {
        return incidentRepository.findAll().stream()
                .filter(i -> i.getStatus() != Incident.IncidentStatus.RESOLVED)
                .map(i -> {
                    Map<String, Object> dto = new LinkedHashMap<>();
                    dto.put("id", i.getId());
                    dto.put("type", i.getType().name());
                    dto.put("severity", i.getSeverity().name());
                    dto.put("detectedAt", i.getDetectedAt().toString());
                    dto.put("status", i.getStatus().name());
                    dto.put("rawDiagnostics", i.getRawDiagnostics());
                    dto.put("node", Map.of(
                            "id", i.getNode().getId(),
                            "hostname", i.getNode().getHostname(),
                            "ipAddress", i.getNode().getIpAddress(),
                            "status", i.getNode().getStatus().name()
                    ));
                    dto.put("vlan", Map.of(
                            "id", i.getVlan().getId(),
                            "vlanNumber", i.getVlan().getVlanNumber(),
                            "name", i.getVlan().getName()
                    ));
                    return dto;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<IncidentDetailDto> getMessagesForSupervisor(Long supervisorId) {
        return snsMessageRepository.findBySupervisorIdOrderByCreatedAtDesc(supervisorId).stream()
                .map(this::toDetailDto)
                .toList();
    }

    private IncidentDetailDto toDetailDto(SnsMessage message) {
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
}
