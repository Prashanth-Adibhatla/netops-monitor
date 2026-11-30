package com.netops.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Internal result object returned by the RAG service to the SNS & MCP services */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RagGenerationResult {
    private boolean available;
    private boolean similarMatchFound;
    private boolean novelIncident;
    private int matchedIncidentCount;
    private String narrative;
    private String possibleRootCauses;
}
