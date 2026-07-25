package com.netops.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "sns_messages")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SnsMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incident_id", nullable = false)
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supervisor_id", nullable = false)
    private Supervisor supervisor;

    /** RAG-generated narrative. Null if RAG service was unreachable at generation time. */
    @Column(columnDefinition = "TEXT")
    private String ragNarrative;

    /** Deterministically built from Incident data - never LLM generated */
    @Column(columnDefinition = "TEXT", nullable = false)
    private String structuredDetails;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeliveryStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant deliveredAt;
    private Instant readAt;
    private Instant acknowledgedAt;

    public enum DeliveryStatus {
        PENDING, QUEUED, DELIVERED, READ, ACKNOWLEDGED, FAILED
    }
}
