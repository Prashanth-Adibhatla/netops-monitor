package com.netops.backend.service;

import com.netops.backend.dto.RagGenerationResult;
import com.netops.backend.entity.Incident;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Generates supervisor-facing incident narratives using a locally hosted small-scale
 * DeepSeek model (served via Ollama) through Spring AI's ChatClient abstraction.
 *
 * Retrieval augmentation pulls context from the pgvector-backed VectorStore, strictly
 * scoped to the incident's VLAN via metadata filtering and a similarity threshold so
 * novel incidents are explicitly distinguished from known historical patterns.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagIncidentService {

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    private static final int MAX_RETRIEVED_DOCS = 4;

    @Value("${netops.rag.similarity-threshold:0.70}")
    private double similarityThreshold;

    public RagGenerationResult generateIncidentNarrative(Incident incident) {
        try {
            String query = buildRetrievalQuery(incident);
            String vlanStr = incident.getVlan().getVlanNumber().toString();

            SearchRequest searchRequest = SearchRequest.query(query)
                    .withTopK(MAX_RETRIEVED_DOCS)
                    .withSimilarityThreshold(similarityThreshold)
                    .withFilterExpression(new FilterExpressionBuilder().eq("vlanNumber", vlanStr).build());

            List<Document> similarPastIncidents = vectorStore.similaritySearch(searchRequest);
            boolean matchFound = !similarPastIncidents.isEmpty();

            String context = similarPastIncidents.stream()
                    .map(Document::getContent)
                    .collect(Collectors.joining("\n---\n"));

            String prompt = buildPrompt(incident, context, matchFound);

            String response = chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content();

            return RagGenerationResult.builder()
                    .available(true)
                    .similarMatchFound(matchFound)
                    .novelIncident(!matchFound)
                    .matchedIncidentCount(similarPastIncidents.size())
                    .narrative(response)
                    .possibleRootCauses(extractRootCauseSection(response))
                    .build();

        } catch (Exception ex) {
            log.warn("RAG generation failed for incident {}: {}. Falling back to structured-only notification.",
                    incident.getId(), ex.getMessage());
            return RagGenerationResult.builder()
                    .available(false)
                    .similarMatchFound(false)
                    .novelIncident(true)
                    .matchedIncidentCount(0)
                    .narrative(null)
                    .possibleRootCauses(null)
                    .build();
        }
    }

    private String buildRetrievalQuery(Incident incident) {
        String diag = incident.getRawDiagnostics() == null ? "" : incident.getRawDiagnostics();
        return String.format(
                "Node %s on VLAN %d experienced %s (severity: %s). Diagnostics: %s",
                incident.getNode().getHostname(),
                incident.getVlan().getVlanNumber(),
                incident.getType(),
                incident.getSeverity(),
                diag
        );
    }

    private String buildPrompt(Incident incident, String retrievedContext, boolean matchFound) {
        return """
                You are a network operations assistant. A network incident has been detected.
                Classification: %s
                Describe the issue clearly for an on-call network engineer and suggest possible
                root causes and remediation steps, using the historical VLAN context below where
                relevant. Do NOT invent specific error codes or metrics that are not present in
                the incident data - those are appended separately in a structured block.

                Incident details:
                - Node: %s
                - VLAN: %d
                - Type: %s
                - Severity: %s
                - Detected at: %s
                - Raw diagnostics: %s

                Relevant historical VLAN incidents and resolutions:
                %s

                Respond with two clearly labeled sections:
                1. Issue Description
                2. Possible Root Causes & Recommended Fix
                """.formatted(
                matchFound ? "KNOWN SIMILAR INCIDENT (historical match found)" : "NOVEL INCIDENT (no prior match in VLAN knowledge base)",
                incident.getNode().getHostname(),
                incident.getVlan().getVlanNumber(),
                incident.getType(),
                incident.getSeverity(),
                incident.getDetectedAt(),
                incident.getRawDiagnostics() == null ? "None" : incident.getRawDiagnostics(),
                retrievedContext.isBlank() ? "None available - this appears to be a novel incident for this VLAN." : retrievedContext
        );
    }

    private String extractRootCauseSection(String fullResponse) {
        if (fullResponse == null) {
            return null;
        }
        int idx = fullResponse.toLowerCase().indexOf("possible root causes");
        return idx >= 0 ? fullResponse.substring(idx) : fullResponse;
    }
}
