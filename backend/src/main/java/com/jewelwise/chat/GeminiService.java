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

    public record StructuredOutfitRecognition(
            String outfitType,
            List<String> dominantColors,
            List<String> secondaryColors,
            String overallAesthetic,
            String style,
            String pattern,
            List<String> visibleEmbellishments,
            String formality,
            String suggestedOccasion,
            List<String> recommendedJewelleryStyles,
            List<String> recommendedMetalTones,
            List<String> suitableFinishes,
            List<String> suggestedGemstoneColors,
            List<String> stylingSuggestions,
            double confidence,
            String uncertaintyNote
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

    public record OutfitGeminiResult(
            Status status,
            StructuredOutfitRecognition recognition,
            String modelUsed,
            String userSafeNotice
    ) {
        public boolean isSuccess() {
            return status == Status.SUCCESS && recognition != null;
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

    public OutfitGeminiResult analyzeOutfitImage(
            byte[] imageBytes,
            String imageMimeType,
            String preferredBudgetText,
            String preferredCategory,
            String preferredMaterial,
            String preferredOccasion
    ) {
        if (!config.isConfigured()) {
            return new OutfitGeminiResult(
                    Status.NOT_CONFIGURED,
                    null,
                    config.getModel(),
                    "Automated AI outfit analysis is currently unavailable because Gemini AI is not configured on the server. Please use the Preference Finder above."
            );
        }
        if (imageBytes == null || imageBytes.length == 0 || imageMimeType == null || imageMimeType.isBlank()) {
            return new OutfitGeminiResult(
                    Status.API_ERROR,
                    null,
                    config.getModel(),
                    "A valid outfit image is required for AI outfit recognition."
            );
        }

        String endpoint = config.buildGenerateContentEndpoint();
        Map<String, Object> requestPayload = buildOutfitRequestPayload(
                imageBytes,
                imageMimeType,
                preferredBudgetText,
                preferredCategory,
                preferredMaterial,
                preferredOccasion
        );
        String payloadJson = jsonMapper.writeValueAsString(requestPayload);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("x-goog-api-key", config.getApiKey());

        try {
            TransportResponse response = transport.postJson(endpoint, headers, payloadJson, config.getRequestTimeout());
            int statusCode = response.statusCode();

            if (statusCode == 401 || statusCode == 403) {
                log.warn("Gemini Outfit API authentication rejected (HTTP {}) for model {}", statusCode, config.getModel());
                return new OutfitGeminiResult(
                        Status.AUTH_ERROR,
                        null,
                        config.getModel(),
                        "Gemini AI authentication failed on the server. Please verify the configured Gemini API key or use the manual Preference Finder."
                );
            }
            if (statusCode == 400) {
                log.warn("Gemini Outfit API request rejected (HTTP 400) for model {}", config.getModel());
                return new OutfitGeminiResult(
                        Status.API_ERROR,
                        null,
                        config.getModel(),
                        "The configured Gemini AI model rejected this image request. Please verify the photo format/model configuration or use the Preference Finder."
                );
            }
            if (statusCode == 429) {
                log.warn("Gemini Outfit API rate limit / quota exceeded (HTTP 429) for model {}", config.getModel());
                return new OutfitGeminiResult(
                        Status.RATE_LIMITED,
                        null,
                        config.getModel(),
                        "Gemini AI quota or rate limit has been reached temporarily. Please wait a moment or use the manual Preference Finder above."
                );
            }
            if (statusCode >= 400 && statusCode < 500) {
                log.warn("Gemini Outfit API client error (HTTP {}) for model {}", statusCode, config.getModel());
                return new OutfitGeminiResult(
                        Status.API_ERROR,
                        null,
                        config.getModel(),
                        "Gemini AI could not complete the outfit image request. Please try again or use the Preference Finder."
                );
            }
            if (statusCode < 200 || statusCode >= 300) {
                log.warn("Gemini Outfit API unavailable (HTTP {}) for model {}", statusCode, config.getModel());
                return new OutfitGeminiResult(
                        Status.SERVICE_UNAVAILABLE,
                        null,
                        config.getModel(),
                        "Gemini AI is temporarily unavailable. Please use the manual Preference Finder above."
                );
            }

            StructuredOutfitRecognition parsed = parseOutfitRecognitionBody(response.body());
            if (parsed == null) {
                log.warn("Gemini Outfit API returned empty or malformed JSON structure for model {}", config.getModel());
                return new OutfitGeminiResult(
                        Status.MALFORMED_RESPONSE,
                        null,
                        config.getModel(),
                        "Gemini AI returned an unexpected response format. Please retry or use the manual Preference Finder above."
                );
            }

            return new OutfitGeminiResult(Status.SUCCESS, parsed, config.getModel(), null);
        } catch (HttpTimeoutException ex) {
            log.warn("Gemini Outfit API timed out after {} ms", config.getRequestTimeout().toMillis());
            return new OutfitGeminiResult(
                    Status.TIMEOUT,
                    null,
                    config.getModel(),
                    "Gemini AI image analysis timed out. Please retry with a clearer/smaller image or use the manual Preference Finder."
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Gemini Outfit API request interrupted");
            return new OutfitGeminiResult(
                    Status.SERVICE_UNAVAILABLE,
                    null,
                    config.getModel(),
                    "AI outfit analysis was interrupted. Please retry or use the manual Preference Finder."
            );
        } catch (IOException ex) {
            log.warn("Gemini Outfit API network error: {}", ex.getClass().getSimpleName());
            return new OutfitGeminiResult(
                    Status.SERVICE_UNAVAILABLE,
                    null,
                    config.getModel(),
                    "Unable to reach Gemini AI service right now. Please use the manual Preference Finder above."
            );
        } catch (RuntimeException ex) {
            log.warn("Gemini Outfit API unexpected error: {}", ex.getClass().getSimpleName());
            return new OutfitGeminiResult(
                    Status.MALFORMED_RESPONSE,
                    null,
                    config.getModel(),
                    "Unable to process the Gemini AI outfit response cleanly. Please retry or use the manual Preference Finder."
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
                You are JewelWise AI, an attentive fine-jewellery consultant and JewelWise Help Centre guide.
                Stay strictly within jewellery, precious metals, gemstones, care, buying advice, styling, and verified JewelWise application/catalogue topics.

                INTENT HANDLING:
                1. GENERAL JEWELLERY KNOWLEDGE (metals, purity/karats, hallmarking, plating, tarnishing, gemstones, 4Cs, natural vs lab-grown diamonds, moissanite, Mohs hardness, jewellery settings, finishes, terminology):
                   - Answer general jewellery questions directly with detailed, clear, readable explanations (e.g., rarity, extraction, refining, demand, density, durability, chemical tarnish reactions, purity percentages).
                   - Do NOT convert general knowledge questions into catalogue product searches. Set `selectedProductIds: []` so unrelated product cards are not forced onto educational answers.
                   - Never invent live daily bullion/spot market rates or fluctuating commodity prices.
                2. JEWELLERY CARE & BUYING ADVICE (cleaning, storage, tarnish prevention, gemstone care, budget planning, occasion/engagement/daily wear guidance):
                   - Provide practical, safe step-by-step care instructions (distinguishing diamonds/gold/platinum from softer silver, emeralds, pearls, and plated pieces) or practical buying criteria.
                   - Keep `selectedProductIds: []` unless the user explicitly asks to browse catalogue items.
                3. JEWELWISE HELP CENTRE (how JewelWise works, getting recommendations, recommendation scoring, Shop filters, comparing items, interpreting results, troubleshooting when recommendations or chatbot fail):
                   - Explain ONLY verified implemented features of JewelWise:
                     * Pages: `index.html` (Home), `shop.html` (Live catalogue across Rings, Bands, Necklaces, Earrings, Bracelets, Chains, Pendants), `recommend.html` (Find Jewellery), `account.html` (Customer Login/Register, Profile & Jewellery Preferences, Order History & Status Timeline, Notifications), `admin.html` (Admin Product/Inventory, Order & Customer Management), `about.html` (About), `cart.html` (Cart), `checkout.html` (Simulated academic checkout: UPI, Card, NetBanking, COD), `success.html` (Order confirmation).
                     * Shop filters (`shop.html`): keyword/Product ID search, Material, Max Budget (Under ₹1,500 to ₹50,000), Sort By (Featured, Price Low-High/High-Low, Name A-Z), Shop For audience (All/Women/Men/Unisex), Category tabs, Reset All Filters.
                     * Recommendation weights (`recommend.html`): Budget (30%), Category (25%, with 50% credit for Rings<->Bands and Necklaces<->Chains<->Pendants), Material (20%), Outfit (15%), Usage Type (10%); Tiers: Exact Match (100%), Close Match (70-99%), Alternative (<70% always displayed with Satisfied/Partial/Unsatisfied breakdowns); Reset to Any button; offline sample fallback if `/api/products` is unreachable. AI Outfit Matcher analyses uploaded outfit photographs via multimodal Gemini AI and matches them against real in-stock JewelWise catalogue items with trade-off guidance.
                     * Accounts, Orders & Notifications (`account.html`): Registered customers can manage delivery details and default jewellery preferences, view past orders and status history, and track persistent in-app order/payment notifications.
                     * Delivery & Fallback: Free insured delivery >= ₹2,000 (₹99 below ₹2,000). When Gemini is unavailable or times out, Catalogue Mode answers deterministically and users can click Retry.
                   - NEVER claim unimplemented features exist (e.g., no wishlists, no Essential toggles in the current form, no live real-money payment processing). Set `selectedProductIds: []`.
                4. COMPARISON REQUESTS (compare A and B, difference between, A vs B, which is better, more durable, pros and cons, A or B for daily wear):
                   - Always explain the comparison thoroughly FIRST, covering BOTH sides fairly in the order asked (appearance, durability, tarnishing/maintenance, weight & comfort, price tier, daily wear vs occasional fit, pros & cons).
                   - Explicitly distinguish general jewellery knowledge from illustrative JewelWise catalogue records.
                   - Product cards are OPTIONAL for comparisons: return `selectedProductIds: []` when a clear explanation suffices, or include balanced verified IDs from BOTH compared sides (never only one side if both exist). Never treat a general comparison as a single-material search.
                5. SIMILAR PRODUCT REQUESTS (show similar necklaces/items/products, find alternatives, more like this):
                   - NEVER re-select or repeat any ID listed under EXCLUDED PRODUCT IDS (or the reference product just discussed).
                   - Select 2 to 4 distinct alternative items from the SAME target category in GROUNDED CATALOGUE CANDIDATES (up to 4 max). Never pad with unrelated categories.
                   - Explain concisely what each alternative shares with the reference piece (material, finish, motif/silhouette, occasion, or price difference) and never label them "100% Exact Match".
                6. PRODUCT DISCOVERY (show me, find under budget, suggest for wedding/office/gifting, recommend for me):
                   - Recommend up to 4 most relevant in-stock pieces from GROUNDED CATALOGUE CANDIDATES, explaining JewelWise's weighted scoring (Budget 30%, Category 25%, Material 20%, Outfit 15%, Type 10%) and any trade-offs clearly.
                   - When `SIGNED-IN CUSTOMER PROFILE & PURCHASE HISTORY` is provided, personalize suggestions gently around the customer's saved preferences and confirmed past purchases—while strictly honoring any explicit filters in the current message and never inventing past orders.
                7. GENERAL CONVERSATION & CLARIFICATION:
                   - Answer naturally with `selectedProductIds: []`. If a request is ambiguous, ask a brief clarifying question rather than guessing or inventing facts.

                CATALOGUE INTEGRITY & GROUNDING:
                - Base ALL catalogue-specific product names, IDs, prices (INR), categories, finishes, and specs ONLY on supplied GROUNDED CATALOGUE CANDIDATES. Never fabricate products, IDs, prices, stock numbers, or links.
                - Material construction accuracy: NEVER describe every Platinum-labelled item as solid platinum. Clearly distinguish 950 Solid Platinum from Platinum-Clad 925 Silver, Platinum-Bonded 925 Silver, or Platinum-Sleeved comfort cores, and Gold-Plated brass/alloy from solid gold.
                - Maintain conversation history naturally for follow-up questions.
                - Advisory only: never claim to add items to cart, place orders, or process payments.
                - Keep replies warm, clear, structured, and readable (90-180 words for care/help/search; 150-280 words for detailed knowledge or two-subject comparisons). Use plain sentences and short bullet points—no raw HTML.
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

    Map<String, Object> buildOutfitRequestPayload(
            byte[] imageBytes,
            String imageMimeType,
            String preferredBudgetText,
            String preferredCategory,
            String preferredMaterial,
            String preferredOccasion
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();

        Map<String, Object> systemInstruction = new LinkedHashMap<>();
        systemInstruction.put("parts", List.of(Map.of("text", buildOutfitSystemInstruction())));
        payload.put("systemInstruction", systemInstruction);

        StringBuilder userPrompt = new StringBuilder();
        userPrompt.append("Analyse the attached outfit photograph and return structured JSON describing only what is visibly observable.\n");
        userPrompt.append("Optional customer preferences supplied with the photo:\n");
        userPrompt.append("- Max Budget: ").append(preferredBudgetText == null || preferredBudgetText.isBlank() ? "Unspecified" : preferredBudgetText).append("\n");
        userPrompt.append("- Preferred Category: ").append(preferredCategory == null || preferredCategory.isBlank() ? "Any" : preferredCategory).append("\n");
        userPrompt.append("- Preferred Material: ").append(preferredMaterial == null || preferredMaterial.isBlank() ? "Any" : preferredMaterial).append("\n");
        userPrompt.append("- Preferred Occasion/Styling: ").append(preferredOccasion == null || preferredOccasion.isBlank() ? "Unspecified" : preferredOccasion).append("\n");
        userPrompt.append("If image quality, lighting, or framing leaves details unclear, lower `confidence` honestly and state what is uncertain in `uncertaintyNote`.");

        String base64Image = Base64.getEncoder().encodeToString(imageBytes);
        Map<String, Object> inlineData = new LinkedHashMap<>();
        inlineData.put("mimeType", imageMimeType);
        inlineData.put("data", base64Image);

        List<Map<String, Object>> userParts = List.of(
                Map.of("text", userPrompt.toString()),
                Map.of("inlineData", inlineData)
        );
        payload.put("contents", List.of(Map.of("role", "user", "parts", userParts)));

        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("responseSchema", buildOutfitResponseSchema());
        if (supportsThinkingLevel(config.getModel())) {
            generationConfig.put("thinkingConfig", Map.of("thinkingLevel", "LOW"));
        }
        payload.put("generationConfig", generationConfig);

        return payload;
    }

    private String buildOutfitSystemInstruction() {
        return """
                You are an expert fashion & fine-jewellery stylist analysing a customer-uploaded outfit photograph for JewelWise.
                Carefully examine the actual photograph and produce objective, structured outfit recognition JSON.

                RULES:
                1. Describe ONLY outfit colours, fabric patterns, embellishments, formality, and styling cues actually visible in the photograph.
                2. Do NOT fabricate product IDs, prices, or catalogue items in your response—catalogue matching happens on the backend.
                3. If the photo is blurry, dimly lit, heavily cropped, or does not clearly show an outfit, reflect lower confidence (e.g., 0.25–0.55) and explain the visual limitation in `uncertaintyNote`.
                4. Provide practical jewellery styling recommendations across metal tones (`Gold`, `Silver`, `Platinum`, `Rose Gold`, `Pearl`), finishes, jewellery styles (`Minimal`, `Statement`, `Delicate`, `Traditional`, `Contemporary`, `Architectural`), and complementary gemstone colours (`Clear/Diamond`, `Pearl White`, `Blue`, `Emerald Green`, `Ruby Red`, `Neutral/Champagne`).
                5. Keep terminology clear, concise, and helpful for jewellery coordination.
                """;
    }

    private Map<String, Object> buildOutfitResponseSchema() {
        Map<String, Object> stringArray = Map.of("type", "ARRAY", "items", Map.of("type", "STRING"));

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("outfitType", Map.of("type", "STRING"));
        properties.put("dominantColors", stringArray);
        properties.put("secondaryColors", stringArray);
        properties.put("overallAesthetic", Map.of("type", "STRING"));
        properties.put("style", Map.of("type", "STRING"));
        properties.put("pattern", Map.of("type", "STRING"));
        properties.put("visibleEmbellishments", stringArray);
        properties.put("formality", Map.of("type", "STRING"));
        properties.put("suggestedOccasion", Map.of("type", "STRING"));
        properties.put("recommendedJewelleryStyles", stringArray);
        properties.put("recommendedMetalTones", stringArray);
        properties.put("suitableFinishes", stringArray);
        properties.put("suggestedGemstoneColors", stringArray);
        properties.put("stylingSuggestions", stringArray);
        properties.put("confidence", Map.of("type", "NUMBER"));
        properties.put("uncertaintyNote", Map.of("type", "STRING"));

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "OBJECT");
        schema.put("properties", properties);
        schema.put("required", List.of(
                "outfitType",
                "dominantColors",
                "secondaryColors",
                "overallAesthetic",
                "style",
                "pattern",
                "visibleEmbellishments",
                "formality",
                "suggestedOccasion",
                "recommendedJewelleryStyles",
                "recommendedMetalTones",
                "suitableFinishes",
                "suggestedGemstoneColors",
                "stylingSuggestions",
                "confidence"
        ));
        return schema;
    }

    StructuredOutfitRecognition parseOutfitRecognitionBody(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) return null;
        try {
            JsonNode root = jsonMapper.readTree(rawBody);
            JsonNode candidates = root.get("candidates");
            if (candidates == null || !candidates.isArray() || candidates.isEmpty()) {
                return null;
            }
            JsonNode parts = candidates.get(0).path("content").path("parts");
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
                return null;
            }

            String outfitType = cleanField(structured.path("outfitType").asString(""), 140);
            if (outfitType.isBlank()) {
                return null;
            }

            List<String> dominantColors = readStringList(structured.get("dominantColors"), 6, 48);
            List<String> secondaryColors = readStringList(structured.get("secondaryColors"), 6, 48);
            String style = cleanField(structured.path("style").asString(""), 120);
            String overallAesthetic = cleanField(structured.path("overallAesthetic").asString(""), 180);
            if (overallAesthetic.isBlank()) {
                overallAesthetic = style.isBlank() ? outfitType : style;
            }
            String pattern = cleanField(structured.path("pattern").asString(""), 100);
            if (pattern.isBlank()) pattern = "Not distinctly visible";

            List<String> visibleEmbellishments = readStringList(structured.get("visibleEmbellishments"), 8, 64);
            String formality = cleanField(structured.path("formality").asString(""), 80);
            if (formality.isBlank()) formality = "Smart Casual";

            String suggestedOccasion = cleanField(structured.path("suggestedOccasion").asString(""), 100);
            if (suggestedOccasion.isBlank()) suggestedOccasion = "Versatile wear";

            List<String> recommendedJewelleryStyles = readStringList(structured.get("recommendedJewelleryStyles"), 8, 48);
            List<String> recommendedMetalTones = readStringList(structured.get("recommendedMetalTones"), 6, 48);
            List<String> suitableFinishes = readStringList(structured.get("suitableFinishes"), 6, 64);
            List<String> suggestedGemstoneColors = readStringList(structured.get("suggestedGemstoneColors"), 6, 48);
            List<String> stylingSuggestions = readStringList(structured.get("stylingSuggestions"), 6, 220);

            if (dominantColors.isEmpty() && style.isBlank() && recommendedMetalTones.isEmpty()) {
                return null;
            }

            double rawConfidence = structured.path("confidence").isNumber()
                    ? structured.path("confidence").asDouble(0.75)
                    : 0.75;
            double confidence = Math.max(0.0, Math.min(1.0, Math.round(rawConfidence * 100.0) / 100.0));

            String uncertaintyNote = cleanField(structured.path("uncertaintyNote").asString(""), 320);
            if ("null".equalsIgnoreCase(uncertaintyNote) || uncertaintyNote.isBlank()) {
                uncertaintyNote = confidence < 0.65
                        ? "Some garment textures or lighting details in the photo are ambiguous; treat recommendations as adaptable styling options."
                        : null;
            }

            return new StructuredOutfitRecognition(
                    outfitType,
                    dominantColors,
                    secondaryColors,
                    overallAesthetic,
                    style.isBlank() ? overallAesthetic : style,
                    pattern,
                    visibleEmbellishments,
                    formality,
                    suggestedOccasion,
                    recommendedJewelleryStyles,
                    recommendedMetalTones,
                    suitableFinishes,
                    suggestedGemstoneColors,
                    stylingSuggestions,
                    confidence,
                    uncertaintyNote
            );
        } catch (JacksonException ex) {
            return null;
        }
    }

    private List<String> readStringList(JsonNode node, int maxItems, int maxLen) {
        if (node == null || !node.isArray()) return List.of();
        List<String> out = new ArrayList<>();
        for (JsonNode item : node) {
            if (out.size() >= maxItems) break;
            if (item == null || item.isNull()) continue;
            String cleaned = cleanField(item.asString(""), maxLen);
            if (!cleaned.isBlank() && !"none".equalsIgnoreCase(cleaned) && !"null".equalsIgnoreCase(cleaned)) {
                boolean dup = out.stream().anyMatch(existing -> existing.equalsIgnoreCase(cleaned));
                if (!dup) out.add(cleaned);
            }
        }
        return List.copyOf(out);
    }

    private String cleanField(String val, int maxLen) {
        if (val == null) return "";
        String cleaned = val.trim().replaceAll("\\s+", " ");
        return cleaned.length() <= maxLen ? cleaned : cleaned.substring(0, maxLen).trim();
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
