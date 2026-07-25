package com.netops.backend.service;

import com.netops.backend.dto.RagGenerationResult;
import com.netops.backend.entity.Incident;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Generates supervisor-facing incident narratives using a locally hosted small-scale
 * DeepSeek model (served via Ollama) through Spring AI's ChatClient abstraction.
 *
 * Retrieval augmentation pulls context from the pgvector-backed VectorStore, which is
 * populated from the `resolved_incidents` table (see KnowledgeBaseIndexingService).
 *
 * Design constraint: the structured error detail block is NEVER produced by this
 * service - it is built deterministically from Incident data elsewhere
 * (see IncidentService#buildStructuredDetails) to avoid hallucinated error codes.
 * This service only produces the narrative + possible root cause explanation, and if
 * unreachable, callers fall back to structured-only notifications.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagIncidentService {

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    private static final int MAX_RETRIEVED_DOCS = 4;

    public RagGenerationResult generateIncidentNarrative(Incident incident) {
        try {
            String query = buildRetrievalQuery(incident);

            List<Document> similarPastIncidents = vectorStore.similaritySearch(
                    SearchRequest.query(query).withTopK(MAX_RETRIEVED_DOCS)
            );

            String context = similarPastIncidents.stream()
                    .map(Document::getContent)
                    .collect(Collectors.joining("\n---\n"));

            String prompt = buildPrompt(incident, context);

            String response = chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content();

            return RagGenerationResult.builder()
                    .available(true)
                    .narrative(response)
                    .possibleRootCauses(extractRootCauseSection(response))
                    .build();

        } catch (Exception ex) {
            // RAG service unreachable/failed - per architecture decision, notification
            // still proceeds with structured error data only, no narrative section.
            log.warn("RAG generation failed for incident {}: {}. Falling back to structured-only notification.",
                    incident.getId(), ex.getMessage());
            return RagGenerationResult.builder()
                    .available(false)
                    .narrative(null)
                    .possibleRootCauses(null)
                    .build();
        }
    }

    private String buildRetrievalQuery(Incident incident) {
        return String.format(
                "Node %s on VLAN %d experienced %s (severity: %s)",
                incident.getNode().getHostname(),
                incident.getVlan().getVlanNumber(),
                incident.getType(),
                incident.getSeverity()
        );
    }

    private String buildPrompt(Incident incident, String retrievedContext) {
        return """
                You are a network operations assistant. A network incident has been detected.
                Describe the issue clearly for a supervisor and suggest possible root causes,
                using the historical context below where relevant. Do NOT invent specific error
                codes or metrics that are not present in the incident data - those are appended
                separately in a structured block.

                Incident details:
                - Node: %s
                - VLAN: %d
                - Type: %s
                - Severity: %s
                - Detected at: %s

                Relevant historical incidents and resolutions (may be empty):
                %s

                Respond with two clearly labeled sections:
                1. Issue Description
                2. Possible Root Causes
                """.formatted(
                incident.getNode().getHostname(),
                incident.getVlan().getVlanNumber(),
                incident.getType(),
                incident.getSeverity(),
                incident.getDetectedAt(),
                retrievedContext.isBlank() ? "None available." : retrievedContext
        );
    }

    private String extractRootCauseSection(String fullResponse) {
        int idx = fullResponse.toLowerCase().indexOf("possible root causes");
        return idx >= 0 ? fullResponse.substring(idx) : fullResponse;
    }
}
