package com.netops.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "incidents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "node_id", nullable = false)
    private NetworkNode node;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vlan_id", nullable = false)
    private Vlan vlan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncidentType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Severity severity;

    @Column(nullable = false)
    private Instant detectedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncidentStatus status;

    /** Raw diagnostic payload captured at detection time (used for structured error block) */
    @Column(columnDefinition = "TEXT")
    private String rawDiagnostics;

    public enum IncidentType {
        NODE_INACTIVITY, LINK_INACTIVITY, PACKET_LOSS, LATENCY_SPIKE
    }

    public enum Severity {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    public enum IncidentStatus {
        OPEN, NOTIFIED, ACKNOWLEDGED, RESOLVED
    }
}
