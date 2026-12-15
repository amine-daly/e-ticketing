package com.eticketing.app.ai;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface KnowledgeChunkRepository extends MongoRepository<KnowledgeChunk, String> {

    List<KnowledgeChunk> findByTenantIdIn(List<String> tenantIds);

    long countByTenantId(String tenantId);

    void deleteByTenantId(String tenantId);
}
