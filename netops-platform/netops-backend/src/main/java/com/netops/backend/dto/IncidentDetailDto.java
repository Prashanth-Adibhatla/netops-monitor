package com.netops.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Response returned to the Android app after authenticated pull.
 * Mirrors the "silent trigger -> authenticated pull" flow.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IncidentDetailDto {
    private Long incidentId;
    private Long snsMessageId;
    private String nodeHostname;
    private Integer vlanNumber;
    private String incidentType;
    private String severity;
    private String detectedAt;

    /** Null if RAG service was unreachable at generation time */
    private String ragNarrative;

    /** Always present - deterministically generated from Incident data */
    private String structuredDetails;

    private String status;
}
