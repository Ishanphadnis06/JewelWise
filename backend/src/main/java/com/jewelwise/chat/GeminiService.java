package com.jewelwise.chat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.*;

@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    public interface GeminiTransport {
        TransportResponse postJson(String url, Map<String, String> headers, String body, Duration timeout)
                throws IOException, InterruptedException;
    }

    public record TransportResponse(int statusCode, String body) {}

    public enum Status {
        SUCCESS,
        NOT_CONFIGURED,
        AUTH_ERROR,
        RATE_LIMITED,
        TIMEOUT,
        API_ERROR,
        SERVICE_UNAVAILABLE,
        MALFORMED_RESPONSE
    }

    public record StructuredChatOutput(
            String reply,
            List<String> selectedProductIds,
            Map<String, String> productReasons,
            String tradeoffSummary,
            List<String> followUpPrompts
    ) {}

    public record GeminiResult(
            Status status,
            StructuredChatOutput output,
            String modelUsed,
            String userSafeNotice
    ) {
        public boolean isSuccess() {
            return status == Status.SUCCESS && output != null;
        }
    }

    private final GeminiConfig config;
    private final JsonMapper jsonMapper;
    private final GeminiTransport transport;

    @Autowired
    public GeminiService(GeminiConfig config) {
        this(config, JsonMapper.builder().build(), createDefaultTransport(config));
    }

    public GeminiService(GeminiConfig config, GeminiTransport transport) {
        this(config, JsonMapper.builder().build(), transport);
    }

    GeminiService(GeminiConfig config, JsonMapper jsonMapper, GeminiTransport transport) {
        this.config = config;
        this.jsonMapper = jsonMapper;
        this.transport = transport;
    }

    private static GeminiTransport createDefaultTransport(GeminiConfig config) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(config.getConnectTimeout())
                .build();
        return (url, headers, body, timeout) -> {
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(timeout)
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            headers.forEach(reqBuilder::header);
            HttpResponse<String> resp = client.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
            return new TransportResponse(resp.statusCode(), resp.body());
        };
    }

    public GeminiResult generateConsultation(
            String userMessage,
            List<ChatHistoryMessage> sanitizedHistory,
            ChatCatalogueService.CatalogueContext catalogueContext
    ) {
        if (!config.isConfigured()) {
            return new GeminiResult(
                    Status.NOT_CONFIGURED,
                    null,
                    config.getModel(),
                    "Live Gemini AI is not configured yet (using JewelWise catalogue assistant)."
            );
        }

        String endpoint = config.buildGenerateContentEndpoint();
        Map<String, Object> requestPayload = buildRequestPayload(userMessage, sanitizedHistory, catalogueContext);
        String payloadJson = jsonMapper.writeValueAsString(requestPayload);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("x-goog-api-key", config.getApiKey());

        try {
            TransportResponse response = transport.postJson(endpoint, headers, payloadJson, config.getRequestTimeout());
            int statusCode = response.statusCode();

            if (statusCode == 400 || statusCode == 401 || statusCode == 403) {
                log.warn("Gemini API authentication/request rejected (HTTP {}) for model {}", statusCode, config.getModel());
                return new GeminiResult(
                        Status.AUTH_ERROR,
                        null,
                        config.getModel(),
                        "Gemini AI could not authorize this request; showing catalogue-backed guidance instead."
                );
            }
            if (statusCode == 429) {
                log.warn("Gemini API rate limit / quota exceeded (HTTP 429) for model {}", config.getModel());
                return new GeminiResult(
                        Status.RATE_LIMITED,
                        null,
                        config.getModel(),
                        "Gemini AI is experiencing high demand right now; showing instant catalogue guidance instead."
                );
            }
            if (statusCode >= 400 && statusCode < 500) {
                log.warn("Gemini API client error (HTTP {}) for model {}", statusCode, config.getModel());
                return new GeminiResult(
                        Status.API_ERROR,
                        null,
                        config.getModel(),
                        "Gemini AI could not complete that request; showing JewelWise catalogue guidance instead."
                );
            }
            if (statusCode < 200 || statusCode >= 300) {
                log.warn("Gemini API unavailable (HTTP {}) for model {}", statusCode, config.getModel());
                return new GeminiResult(
                        Status.SERVICE_UNAVAILABLE,
                        null,
                        config.getModel(),
                        "Gemini AI is temporarily unavailable; showing JewelWise catalogue guidance instead."
                );
            }

            StructuredChatOutput parsed = parseGeminiResponseBody(response.body());
            if (parsed == null || parsed.reply().isBlank()) {
                log.warn("Gemini API returned empty or unparseable JSON structure for model {}", config.getModel());
                return new GeminiResult(
                        Status.MALFORMED_RESPONSE,
                        null,
                        config.getModel(),
                        "Gemini AI response was incomplete; showing verified catalogue guidance instead."
                );
            }

            return new GeminiResult(Status.SUCCESS, parsed, config.getModel(), null);
        } catch (HttpTimeoutException ex) {
            log.warn("Gemini API timed out after {} ms", config.getRequestTimeout().toMillis());
            return new GeminiResult(
                    Status.TIMEOUT,
                    null,
                    config.getModel(),
                    "Gemini AI took longer than expected; showing instant catalogue results instead."
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Gemini API request interrupted");
            return new GeminiResult(
                    Status.SERVICE_UNAVAILABLE,
                    null,
                    config.getModel(),
                    "Gemini AI request was interrupted; showing catalogue results instead."
            );
        } catch (IOException ex) {
            log.warn("Gemini API network error: {}", ex.getClass().getSimpleName());
            return new GeminiResult(
                    Status.SERVICE_UNAVAILABLE,
                    null,
                    config.getModel(),
                    "Unable to reach Gemini AI right now; showing JewelWise catalogue guidance instead."
            );
        } catch (RuntimeException ex) {
            log.warn("Gemini API unexpected error: {}", ex.getClass().getSimpleName());
            return new GeminiResult(
                    Status.MALFORMED_RESPONSE,
                    null,
                    config.getModel(),
                    "Gemini AI response could not be processed cleanly; showing verified catalogue guidance instead."
            );
        }
    }

    Map<String, Object> buildRequestPayload(
            String userMessage,
            List<ChatHistoryMessage> sanitizedHistory,
            ChatCatalogueService.CatalogueContext catalogueContext
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();

        // 1. System Instruction
        Map<String, Object> systemInstruction = new LinkedHashMap<>();
        systemInstruction.put("parts", List.of(Map.of("text", buildSystemInstruction())));
        payload.put("systemInstruction", systemInstruction);

        // 2. Bounded multi-turn contents (role must only be "user" or "model")
        List<Map<String, Object>> contents = new ArrayList<>();
        if (sanitizedHistory != null) {
            for (ChatHistoryMessage turn : sanitizedHistory) {
                if (turn != null && turn.isValidTurn()) {
                    String geminiRole = "assistant".equals(turn.normalizedRole()) ? "model" : "user";
                    contents.add(Map.of(
                            "role", geminiRole,
                            "parts", List.of(Map.of("text", turn.sanitizedContent()))
                    ));
                }
            }
        }

        // Ground current turn strictly with live candidate slice + weighted match calculations
        String groundedPrompt = "CUSTOMER MESSAGE:\n" + (userMessage == null ? "" : userMessage.trim())
                + "\n\n" + catalogueContext.promptCatalogueBlock();
        contents.add(Map.of(
                "role", "user",
                "parts", List.of(Map.of("text", groundedPrompt))
        ));
        payload.put("contents", contents);

        // 3. Structured JSON generationConfig (no deprecated temperature/topP/topK on Gemini 4)
        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("responseSchema", buildResponseSchema());
        if (supportsThinkingLevel(config.getModel())) {
            generationConfig.put("thinkingConfig", Map.of("thinkingLevel", "LOW"));
        }
        payload.put("generationConfig", generationConfig);

        return payload;
    }

    private boolean supportsThinkingLevel(String modelName) {
        if (modelName == null) return false;
        String lower = modelName.toLowerCase(Locale.ROOT);
        return lower.contains("gemini-4") || lower.contains("gemini-3");
    }

    private String buildSystemInstruction() {
        return """
                You are JewelWise AI, an attentive fine-jewellery shopping consultant for JewelWise.
                Stay strictly within jewellery, materials, care, styling, and JewelWise catalogue/store topics.

                INTENT HANDLING:
                1. COMPARISON REQUESTS (compare A and B, difference between, A vs B, which is better, more durable, pros and cons, A or B for daily wear):
                   - Always explain the comparison thoroughly FIRST, covering BOTH sides fairly in the order asked.
                   - Cover key practical factors where relevant: appearance, durability, tarnishing/maintenance, weight & comfort, price/affordability, suitability for daily wear vs special occasions, pros & cons, and which customer suits each choice.
                   - Explicitly distinguish general jewellery knowledge from specific JewelWise catalogue records (and note when a catalogue spec is illustrative).
                   - Product cards are OPTIONAL for comparisons: return `selectedProductIds: []` when a clear explanation suffices, or include balanced verified IDs from BOTH compared sides (never only one side if both exist). Never treat a general comparison as a single-material search.
                2. PRODUCT DISCOVERY (show me, find under budget, suggest for wedding/office/gifting):
                   - Recommend up to 4 most relevant pieces from GROUNDED CATALOGUE CANDIDATES, explaining JewelWise's weighted scoring transparently (Budget 30%, Category 25%, Material 20%, Outfit 15%, Type 10%) and any trade-offs clearly.
                3. GENERAL CONVERSATION & CARE / STORE POLICY:
                   - Answer naturally and helpfully without forcing product cards (`selectedProductIds: []`).

                CATALOGUE INTEGRITY & GROUNDING:
                - Base ALL catalogue-specific product names, IDs, prices (INR), categories, finishes, and specs ONLY on the supplied GROUNDED CATALOGUE CANDIDATES. Never invent products, IDs, prices, discounts, stock numbers, or links.
                - Material construction accuracy: NEVER describe every Platinum-labelled item as solid platinum. Clearly distinguish 950 Solid Platinum from Platinum-Clad 925 Silver, Platinum-Bonded 925 Silver, or Platinum-Sleeved comfort cores. Likewise NEVER describe Gold-Plated brass/alloy or silver-plated items as solid precious metal.
                - Use conversation history naturally for follow-up questions (e.g., comparing against a previously discussed metal or category).
                - Advisory only: never claim to add items to cart, place orders, or process payments.
                - Keep replies warm, clear, practical, and concise (80-160 words for search/general chat; 140-260 words for detailed two-subject comparisons). Use plain sentences and short bullet points—no raw HTML.
                - Provide 2-3 short, useful followUpPrompts tailored to the conversation.
                """;
    }

    private Map<String, Object> buildResponseSchema() {
        Map<String, Object> reasonItemSchema = new LinkedHashMap<>();
        reasonItemSchema.put("type", "OBJECT");
        reasonItemSchema.put("properties", Map.of(
                "productId", Map.of("type", "STRING"),
                "reason", Map.of("type", "STRING")
        ));
        reasonItemSchema.put("required", List.of("productId", "reason"));

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("reply", Map.of("type", "STRING"));
        properties.put("selectedProductIds", Map.of(
                "type", "ARRAY",
                "items", Map.of("type", "STRING")
        ));
        properties.put("productReasons", Map.of(
                "type", "ARRAY",
                "items", reasonItemSchema
        ));
        properties.put("tradeoffSummary", Map.of("type", "STRING"));
        properties.put("followUpPrompts", Map.of(
                "type", "ARRAY",
                "items", Map.of("type", "STRING")
        ));

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "OBJECT");
        schema.put("properties", properties);
        schema.put("required", List.of("reply", "selectedProductIds", "followUpPrompts"));
        return schema;
    }

    StructuredChatOutput parseGeminiResponseBody(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) return null;
        try {
            JsonNode root = jsonMapper.readTree(rawBody);
            JsonNode candidates = root.get("candidates");
            if (candidates == null || !candidates.isArray() || candidates.isEmpty()) {
                return null;
            }
            JsonNode first = candidates.get(0);
            JsonNode parts = first.path("content").path("parts");
            if (!parts.isArray() || parts.isEmpty()) {
                return null;
            }

            StringBuilder textBuilder = new StringBuilder();
            for (JsonNode part : parts) {
                if (part.has("text") && !part.get("text").isNull()) {
                    textBuilder.append(part.get("text").asString(""));
                }
            }
            String candidateText = stripCodeFences(textBuilder.toString().trim());
            if (candidateText.isBlank()) return null;

            JsonNode structured = tryParseJsonObject(candidateText);
            if (structured == null) {
                // Plain text fallback if model returned non-JSON text despite mime type
                String cleanText = candidateText.length() > 2600 ? candidateText.substring(0, 2600) : candidateText;
                return new StructuredChatOutput(cleanText, List.of(), Map.of(), null, List.of());
            }

            String reply = structured.path("reply").asString("").trim();
            if (reply.isBlank()) return null;
            if (reply.length() > 2800) reply = reply.substring(0, 2800);

            List<String> selectedIds = new ArrayList<>();
            JsonNode idsNode = structured.get("selectedProductIds");
            if (idsNode != null && idsNode.isArray()) {
                for (JsonNode idNode : idsNode) {
                    String pid = idNode.asString("").trim().toUpperCase(Locale.ROOT);
                    if (!pid.isEmpty() && !selectedIds.contains(pid)) {
                        selectedIds.add(pid);
                    }
                }
            }

            Map<String, String> reasons = new LinkedHashMap<>();
            JsonNode reasonsNode = structured.get("productReasons");
            if (reasonsNode != null && reasonsNode.isArray()) {
                for (JsonNode item : reasonsNode) {
                    String pid = item.path("productId").asString("").trim().toUpperCase(Locale.ROOT);
                    String reason = item.path("reason").asString("").trim();
                    if (!pid.isEmpty() && !reason.isEmpty()) {
                        reasons.put(pid, reason.length() > 260 ? reason.substring(0, 260) : reason);
                    }
                }
            }

            String tradeoffSummary = structured.path("tradeoffSummary").asString("").trim();
            if (tradeoffSummary.isEmpty() || "null".equalsIgnoreCase(tradeoffSummary)) {
                tradeoffSummary = null;
            } else if (tradeoffSummary.length() > 360) {
                tradeoffSummary = tradeoffSummary.substring(0, 360);
            }

            List<String> followUps = new ArrayList<>();
            JsonNode followNode = structured.get("followUpPrompts");
            if (followNode != null && followNode.isArray()) {
                for (JsonNode fn : followNode) {
                    String f = fn.asString("").trim();
                    if (!f.isEmpty() && f.length() <= 100 && followUps.size() < 3) {
                        followUps.add(f);
                    }
                }
            }

            return new StructuredChatOutput(reply, selectedIds, reasons, tradeoffSummary, followUps);
        } catch (JacksonException ex) {
            return null;
        }
    }

    private JsonNode tryParseJsonObject(String text) {
        try {
            JsonNode node = jsonMapper.readTree(text);
            return node != null && node.isObject() ? node : null;
        } catch (JacksonException ex) {
            return null;
        }
    }

    private String stripCodeFences(String text) {
        if (text.startsWith("```")) {
            text = text.replaceFirst("^```[a-zA-Z0-9]*\\s*", "");
            text = text.replaceFirst("\\s*```$", "");
        }
        return text.trim();
    }
}
