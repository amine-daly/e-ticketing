package com.eticketing.app.ai;

import com.eticketing.app.ai.AiDtos.Citation;
import com.eticketing.app.web.error.ApiExceptions.BadRequestException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lightweight Spring RestClient wrapper for the Google Gemini REST API
 * with automatic model fallback and retry resilience.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class GeminiClient {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models";

    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.model.chat:gemini-3.5-flash-lite}")
    private String chatModel;

    @Value("${gemini.model.embedding:gemini-embedding-001}")
    private String embeddingModel;

    private RestClient restClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(25));
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public String getChatModel() {
        return chatModel;
    }

    public String getEmbeddingModel() {
        return embeddingModel;
    }

    public List<Double> embed(String text) {
        ensureApiKey();
        String url = BASE_URL + "/" + embeddingModel + ":embedContent?key=" + apiKey;
        Map<String, Object> body = Map.of(
                "content", Map.of("parts", List.of(Map.of("text", text)))
        );

        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                JsonNode root = restClient().post()
                        .uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class);

                if (root == null || !root.has("embedding") || !root.get("embedding").has("values")) {
                    throw new IllegalStateException("Gemini embedding response missing values");
                }
                List<Double> vector = new ArrayList<>();
                for (JsonNode v : root.get("embedding").get("values")) {
                    vector.add(v.asDouble());
                }
                return vector;
            } catch (RuntimeException ex) {
                lastError = ex;
                log.warn("Gemini embed attempt {} failed: {}", attempt, ex.getMessage());
            }
        }
        throw lastError;
    }

    public StructuredAnswer generateStructuredAnswer(String systemPrompt, String userPrompt) {
        ensureApiKey();

        Map<String, Object> responseSchema = Map.of(
                "type", "OBJECT",
                "properties", Map.of(
                        "answer", Map.of("type", "STRING"),
                        "confidence", Map.of("type", "STRING"),
                        "citations", Map.of(
                                "type", "ARRAY",
                                "items", Map.of(
                                        "type", "OBJECT",
                                        "properties", Map.of(
                                                "sourceType", Map.of("type", "STRING"),
                                                "title", Map.of("type", "STRING"),
                                                "snippet", Map.of("type", "STRING")
                                        ),
                                        "required", List.of("sourceType", "title", "snippet")
                                )
                        )
                ),
                "required", List.of("answer", "confidence", "citations")
        );

        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", userPrompt))
                )),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "responseMimeType", "application/json",
                        "responseSchema", responseSchema
                )
        );

        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(chatModel);
        candidates.add("gemini-3.5-flash-lite");
        candidates.add("gemini-flash-lite-latest");
        candidates.add("gemini-3.5-flash");
        candidates.add("gemini-flash-latest");

        RuntimeException lastError = null;
        for (String model : candidates) {
            String url = BASE_URL + "/" + model + ":generateContent?key=" + apiKey;
            try {
                JsonNode root = restClient().post()
                        .uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class);

                String rawText = extractCandidateText(root);
                return parseStructured(rawText, model);
            } catch (RuntimeException ex) {
                lastError = ex;
                log.warn("Gemini generateContent failed for model {}: {}", model, ex.getMessage());
            }
        }
        throw lastError != null ? lastError : new IllegalStateException("All Gemini models failed");
    }

    private StructuredAnswer parseStructured(String rawText, String modelUsed) {
        try {
            JsonNode parsed = objectMapper.readTree(rawText);
            String answer = parsed.path("answer").asText(rawText);
            String confidence = parsed.path("confidence").asText("MEDIUM");
            List<Citation> citations = new ArrayList<>();
            if (parsed.has("citations") && parsed.get("citations").isArray()) {
                for (JsonNode c : parsed.get("citations")) {
                    citations.add(Citation.builder()
                            .sourceType(c.path("sourceType").asText("CONTEXT"))
                            .title(c.path("title").asText(""))
                            .snippet(c.path("snippet").asText(""))
                            .build());
                }
            }
            return new StructuredAnswer(answer, confidence, citations, modelUsed);
        } catch (Exception ex) {
            log.warn("Failed to parse structured JSON from Gemini; returning raw text", ex);
            return new StructuredAnswer(rawText, "MEDIUM", List.of(), modelUsed);
        }
    }

    private String extractCandidateText(JsonNode root) {
        if (root == null || !root.has("candidates") || root.get("candidates").isEmpty()) {
            throw new IllegalStateException("Gemini returned no candidates");
        }
        JsonNode parts = root.get("candidates").get(0).path("content").path("parts");
        if (!parts.isArray() || parts.isEmpty()) {
            throw new IllegalStateException("Gemini candidate missing content parts");
        }
        return parts.get(0).path("text").asText("");
    }

    private void ensureApiKey() {
        if (apiKey == null || apiKey.isBlank()) {
            throw new BadRequestException("GEMINI_API_KEY is not configured on the backend");
        }
    }

    public record StructuredAnswer(String answer, String confidence, List<Citation> citations, String modelUsed) {
    }
}
