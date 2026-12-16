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
                     * Recommendation weights (`recommend.html`): Budget (30%), Category (25%, with 50% credit for Rings<->Bands and Necklaces<->Chains<->Pendants), Material (20%), Outfit (15%), Usage Type (10%); Tiers: Exact Match (100%), Close Match (70-99%), Alternative (<70% always displayed with Satisfied/Partial/Unsatisfied breakdowns); Reset to Any button; offline sample fallback if `/api/products` is unreachable. AI Outfit Matcher previews uploaded outfit images in the browser.
                     * Accounts, Orders & Notifications (`account.html`): Registered customers can manage delivery details and default jewellery preferences, view past orders and status history, and track persistent in-app order/payment notifications.
                     * Delivery & Fallback: Free insured delivery >= ₹2,000 (₹99 below ₹2,000). When Gemini is unavailable or times out, Catalogue Mode answers deterministically and users can click Retry.
                   - NEVER claim unimplemented features exist (e.g., no automated AI outfit photo vision analysis, no wishlists, no Essential toggles in the current form, no live real-money payment processing). Set `selectedProductIds: []`.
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
