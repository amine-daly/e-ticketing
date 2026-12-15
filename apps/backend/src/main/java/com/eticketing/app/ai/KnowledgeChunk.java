package com.eticketing.app.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * Stores embedded knowledge chunks in MongoDB with strict tenant isolation.
 */
@Document("knowledge_chunks")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeChunk {

    @Id
    private String id;

    /**
     * Tenant/company identifier (e.g. "cmp_comfort_go") or "GLOBAL" for shared platform policies.
     */
    @Indexed
    private String tenantId;

    private String sourceType;
    private String sourceId;
    private String title;
    private String content;
    private List<Double> embedding;
    private Instant createdAt;
}
