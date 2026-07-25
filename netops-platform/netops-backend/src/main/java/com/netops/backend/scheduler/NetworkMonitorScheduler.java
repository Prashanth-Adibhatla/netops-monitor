package com.netops.backend.scheduler;

import com.netops.backend.entity.Incident;
import com.netops.backend.entity.NetworkNode;
import com.netops.backend.repository.NetworkNodeRepository;
import com.netops.backend.service.IncidentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Polls node heartbeat timestamps on a fixed schedule. Any node whose last heartbeat
 * exceeds the configured inactivity threshold triggers a fresh incident.
 *
 * Per architecture decision: NO cooldown/debounce logic. Every detected inactivity
 * window generates a new incident + notification, even for flapping links.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NetworkMonitorScheduler {

    private final NetworkNodeRepository nodeRepository;
    private final IncidentService incidentService;

    @Value("${netops.monitor.inactivity-threshold-seconds:60}")
    private long inactivityThresholdSeconds;

    /** Runs every 15 seconds - adjust via netops.monitor.poll-interval-ms */
    @Scheduled(fixedRateString = "${netops.monitor.poll-interval-ms:15000}")
    public void checkForInactiveNodes() {
        Instant threshold = Instant.now().minus(inactivityThresholdSeconds, ChronoUnit.SECONDS);

        List<NetworkNode> inactiveNodes = nodeRepository
                .findByLastHeartbeatBeforeAndStatusNot(threshold, NetworkNode.NodeStatus.DOWN);

        if (inactiveNodes.isEmpty()) {
            return;
        }

        log.info("Detected {} inactive node(s) past threshold of {}s", inactiveNodes.size(), inactivityThresholdSeconds);

        for (NetworkNode node : inactiveNodes) {
            node.setStatus(NetworkNode.NodeStatus.DOWN);
            nodeRepository.save(node);

            incidentService.raiseIncident(
                    node,
                    Incident.IncidentType.NODE_INACTIVITY,
                    determineSeverity(node),
                    buildRawDiagnostics(node, threshold)
            );
        }
    }

    private Incident.Severity determineSeverity(NetworkNode node) {
        // Simple heuristic - can be extended with link-count/mesh-criticality weighting
        return Incident.Severity.HIGH;
    }

    private String buildRawDiagnostics(NetworkNode node, Instant threshold) {
        return String.format(
                "{\"hostname\":\"%s\",\"ip\":\"%s\",\"lastHeartbeat\":\"%s\",\"thresholdBreachedAt\":\"%s\"}",
                node.getHostname(), node.getIpAddress(), node.getLastHeartbeat(), threshold
        );
    }
}
