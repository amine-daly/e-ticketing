package com.eticketing.app.ai;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

public class AiDtos {

    @Data
    public static class AiAskRequest {
        @NotBlank(message = "question is required")
        private String question;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Citation {
        private String sourceType;
        private String title;
        private String snippet;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RetrievedChunk {
        private String sourceType;
        private String sourceId;
        private String title;
        private String content;
        private double score;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiAskResponse {
        private String answer;
        private String confidence;
        private String tenantId;
        private String model;
        private List<Citation> citations;
        private List<RetrievedChunk> retrievedChunks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IngestResponse {
        private String tenantId;
        private int chunksIndexed;
        private String embeddingModel;
    }
}
