package com.netops.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Internal result object returned by the RAG service to the SNS service */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RagGenerationResult {
    private boolean available;
    private String narrative;
    private String possibleRootCauses;
}
