package com.eticketing.app.ai;

import com.eticketing.app.ai.AiDtos.AiAskResponse;
import com.eticketing.app.ai.AiDtos.RetrievedChunk;
import com.eticketing.app.ai.GeminiClient.StructuredAnswer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Multi-tenant RAG query pipeline:
 * 1. Ensure tenant chunks are indexed
 * 2. Embed user question
 * 3. Filter chunks strictly by [companyId, GLOBAL] and rank by cosine similarity
 * 4. Generate grounded structured JSON answer with Gemini
 */
@Service
@RequiredArgsConstructor
public class RagQueryService {

    private static final int TOP_K = 5;

    private final KnowledgeChunkRepository chunkRepository;
    private final RagIngestionService ingestionService;
    private final GeminiClient geminiClient;

    public AiAskResponse ask(String question, String companyId) {
        if (chunkRepository.countByTenantId(companyId) == 0) {
            ingestionService.ingestCompanyKnowledge(companyId);
        }

        List<Double> queryVector = geminiClient.embed(question);
        List<KnowledgeChunk> tenantChunks = chunkRepository.findByTenantIdIn(
                List.of(companyId, RagIngestionService.GLOBAL_TENANT));

        List<ScoredChunk> topChunks = tenantChunks.stream()
                .filter(c -> c.getEmbedding() != null && !c.getEmbedding().isEmpty())
                .map(c -> new ScoredChunk(c, cosineSimilarity(queryVector, c.getEmbedding())))
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(TOP_K)
                .toList();

        String contextBlock = topChunks.isEmpty()
                ? "No indexed company records found."
                : topChunks.stream()
                        .map(sc -> String.format("[%s | %s | score=%.3f]\n%s",
                                sc.chunk().getSourceType(),
                                sc.chunk().getTitle(),
                                sc.score(),
                                sc.chunk().getContent()))
                        .collect(Collectors.joining("\n\n"));

        String systemPrompt = """
                You are the Operations AI Copilot for company '%s'.
                Write clear, helpful, comprehensive answers in plain business language for an operations manager.
                Never use internal technical jargon like "context chunks", "RAG", "embeddings", or "vector search" in your answer.
                Base your answer strictly on the provided company records and policies.
                If the company has no trips or buses yet, state that clearly and suggest checking Operations -> Trips or Buses.
                """.formatted(companyId);

        String userPrompt = """
                CONTEXT CHUNKS:
                %s

                QUESTION:
                %s
                """.formatted(contextBlock, question);

        StructuredAnswer structured = geminiClient.generateStructuredAnswer(systemPrompt, userPrompt);

        List<RetrievedChunk> retrieved = topChunks.stream()
                .map(sc -> RetrievedChunk.builder()
                        .sourceType(sc.chunk().getSourceType())
                        .sourceId(sc.chunk().getSourceId())
                        .title(sc.chunk().getTitle())
                        .content(sc.chunk().getContent())
                        .score(Math.round(sc.score() * 1000.0) / 1000.0)
                        .build())
                .toList();

        return AiAskResponse.builder()
                .answer(structured.answer())
                .confidence(structured.confidence())
                .tenantId(companyId)
                .model(structured.modelUsed())
                .citations(structured.citations())
                .retrievedChunks(retrieved)
                .build();
    }

    private double cosineSimilarity(List<Double> a, List<Double> b) {
        int len = Math.min(a.size(), b.size());
        if (len == 0) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < len; i++) {
            double va = a.get(i);
            double vb = b.get(i);
            dot += va * vb;
            normA += va * va;
            normB += vb * vb;
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        return denom == 0.0 ? 0.0 : dot / denom;
    }

    private record ScoredChunk(KnowledgeChunk chunk, double score) {
    }
}
