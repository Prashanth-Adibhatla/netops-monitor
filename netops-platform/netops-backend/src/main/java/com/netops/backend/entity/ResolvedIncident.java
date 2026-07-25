package com.netops.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "resolved_incidents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResolvedIncident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "original_incident_id", nullable = false)
    private Incident originalIncident;

    @Column(nullable = false)
    private String nodeHostname;

    @Column(nullable = false)
    private Integer vlanNumber;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String resolutionNotes;

    @Column(columnDefinition = "TEXT")
    private String rootCauseConfirmed;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by", nullable = false)
    private Supervisor resolvedBy;

    @Column(nullable = false)
    private Instant resolvedAt;

    /** Embedding vector reference for pgvector-backed retrieval (Spring AI VectorStore document id) */
    private String vectorDocId;
}
