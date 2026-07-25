package com.netops.backend.service;

import com.netops.backend.entity.ResolvedIncident;
import com.netops.backend.repository.ResolvedIncidentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Closed feedback loop: every time a supervisor submits a resolution report from the
 * Android app, that report is embedded and stored in the pgvector VectorStore so future
 * RAG generations can retrieve it as historical context. This is how the knowledge base
 * grows organically from real resolved cases instead of a static corpus.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseIndexingService {

    private final VectorStore vectorStore;
    private final ResolvedIncidentRepository resolvedIncidentRepository;

    public void indexResolvedIncident(ResolvedIncident resolved) {
        String content = String.format(
                "Node: %s | VLAN: %d | Resolution: %s | Confirmed root cause: %s",
                resolved.getNodeHostname(),
                resolved.getVlanNumber(),
                resolved.getResolutionNotes(),
                resolved.getRootCauseConfirmed() == null ? "Not specified" : resolved.getRootCauseConfirmed()
        );

        String docId = UUID.randomUUID().toString();

        Document document = new Document(
                docId,
                content,
                Map.of(
                        "resolvedIncidentId", resolved.getId().toString(),
                        "vlanNumber", resolved.getVlanNumber().toString(),
                        "nodeHostname", resolved.getNodeHostname()
                )
        );

        vectorStore.add(List.of(document));

        resolved.setVectorDocId(docId);
        resolvedIncidentRepository.save(resolved);

        log.info("Indexed resolved incident {} into RAG knowledge base (docId={})",
                resolved.getId(), docId);
    }
}
