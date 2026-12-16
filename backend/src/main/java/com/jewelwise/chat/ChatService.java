package com.jewelwise.chat;

import com.jewelwise.auth.AuthContext;
import com.jewelwise.auth.AuthenticatedUser;
import com.jewelwise.chat.ChatCatalogueService.ChatIntent;
import com.jewelwise.chat.ChatCatalogueService.CustomerChatProfile;
import com.jewelwise.chat.ChatCatalogueService.ScoredProduct;
import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class ChatService {

    private final ProductRepository products;
    private final ChatCatalogueService catalogueService;
    private final GeminiService geminiService;
    private final GeminiConfig geminiConfig;
    private final JewelleryKnowledgeService knowledgeService;

    @Autowired
    public ChatService(
            ProductRepository products,
            ChatCatalogueService catalogueService,
            GeminiService geminiService,
            GeminiConfig geminiConfig,
            JewelleryKnowledgeService knowledgeService
    ) {
        this.products = products;
        this.catalogueService = catalogueService;
        this.geminiService = geminiService;
        this.geminiConfig = geminiConfig;
        this.knowledgeService = knowledgeService;
    }

    public ChatService(
            ProductRepository products,
            ChatCatalogueService catalogueService,
            GeminiService geminiService,
            GeminiConfig geminiConfig
    ) {
        this(products, catalogueService, geminiService, geminiConfig, new JewelleryKnowledgeService());
    }

    public ChatService(ProductRepository products) {
        this.products = products;
        this.catalogueService = new ChatCatalogueService(products);
        this.geminiConfig = new GeminiConfig("", GeminiConfig.DEFAULT_MODEL);
        this.geminiService = new GeminiService(this.geminiConfig);
        this.knowledgeService = new JewelleryKnowledgeService();
    }

    public ChatResponse respond(String rawMessage) {
        return respond(new ChatRequest(rawMessage, List.of()));
    }

    public ChatResponse respond(ChatRequest request) {
        String msg = (request == null || request.message() == null) ? "" : request.message().trim();
        if (msg.isBlank()) {
            throw new IllegalArgumentException("Please enter a message.");
        }

        List<ChatHistoryMessage> sanitizedHistory = sanitizeHistory(
                request.history(),
                geminiConfig.getMaxHistoryMessages()
        );

        AuthenticatedUser currentUser = AuthContext.getCurrentUser();
        Long authUserId = currentUser != null ? currentUser.userId() : null;

        ChatCatalogueService.CatalogueContext ctx = catalogueService.buildContext(
                msg,
                sanitizedHistory,
                geminiConfig.getMaxCatalogueCandidates(),
                request != null ? request.contextProductId() : null,
                authUserId
        );

        GeminiService.GeminiResult geminiResult = geminiService.generateConsultation(msg, sanitizedHistory, ctx);
        if (geminiResult.isSuccess()) {
            return buildGeminiChatResponse(ctx, geminiResult);
        }

        return buildFallbackResponse(msg, ctx, geminiResult);
    }

    private List<ChatHistoryMessage> sanitizeHistory(List<ChatHistoryMessage> rawHistory, int maxTurns) {
        if (rawHistory == null || rawHistory.isEmpty()) return List.of();
        List<ChatHistoryMessage> valid = new ArrayList<>();
        for (ChatHistoryMessage turn : rawHistory) {
            if (turn != null && turn.isValidTurn()) {
                valid.add(new ChatHistoryMessage(turn.normalizedRole(), turn.sanitizedContent()));
            }
        }
        if (valid.size() <= maxTurns) return List.copyOf(valid);
        return List.copyOf(valid.subList(valid.size() - maxTurns, valid.size()));
    }

    private ChatResponse buildGeminiChatResponse(
            ChatCatalogueService.CatalogueContext ctx,
            GeminiService.GeminiResult geminiResult
    ) {
        GeminiService.StructuredChatOutput output = geminiResult.output();
        ChatCatalogueService.ExtractedPreferences prefs = ctx.preferences();
        List<ProductResponse> hydratedSuggestions = new ArrayList<>();
        List<ChatResponse.RecommendedItem> recommendedItems = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        Set<String> excludedIds = new HashSet<>();
        for (String ex : prefs.excludedProductIds()) {
            if (ex != null && !ex.isBlank()) {
                excludedIds.add(ex.trim().toUpperCase(Locale.ROOT));
            }
        }
        if (prefs.referenceProductId() != null) {
            excludedIds.add(prefs.referenceProductId().trim().toUpperCase(Locale.ROOT));
        }

        ScoredProduct refSp = prefs.referenceProductId() != null
                ? ctx.allProductsById().get(prefs.referenceProductId().toUpperCase(Locale.ROOT))
                : null;
        ProductResponse refProduct = refSp != null ? refSp.product() : null;

        boolean allowCatalogueCards = prefs.intent() == ChatIntent.PRODUCT_DISCOVERY
                || prefs.isSimilarProductsIntent()
                || prefs.isComparisonIntent()
                || prefs.intent() == ChatIntent.BUYING_ADVICE
                || prefs.intent() == ChatIntent.GENERAL_CONVERSATION
                || !prefs.explicitProductIds().isEmpty();

        if (allowCatalogueCards) {
            for (String rawId : output.selectedProductIds()) {
                if (hydratedSuggestions.size() >= 4) break;
                String normalizedId = rawId == null ? "" : rawId.trim().toUpperCase(Locale.ROOT);
                if (normalizedId.isEmpty() || excludedIds.contains(normalizedId) || !seenIds.add(normalizedId)) {
                    continue;
                }

                ScoredProduct sp = ctx.allProductsById().get(normalizedId);
                if (sp != null) {
                    ProductResponse p = sp.product();
                    if (prefs.isSimilarProductsIntent()
                            && !catalogueService.matchesSimilarConstraints(prefs, refProduct, p)) {
                        continue;
                    }
                    hydratedSuggestions.add(p);
                    String geminiReason = output.productReasons().get(normalizedId);
                    String reason = (geminiReason != null && !geminiReason.isBlank()) ? geminiReason : sp.rationale();
                    // Never attach a fake "100% Exact Match" badge on comparisons or similarity alternatives
                    Double score = (prefs.isComparisonIntent() || prefs.isSimilarProductsIntent()) ? null : sp.matchScore();
                    String tier = prefs.isComparisonIntent()
                            ? "comparison"
                            : (prefs.isSimilarProductsIntent() ? "similar" : sp.matchTier());
                    String tierLabel = prefs.isComparisonIntent()
                            ? "Comparison Example"
                            : (prefs.isSimilarProductsIntent() ? "Similar Alternative" : sp.tierLabel());
                    recommendedItems.add(new ChatResponse.RecommendedItem(
                            p,
                            score,
                            tier,
                            tierLabel,
                            reason,
                            (prefs.isComparisonIntent() || prefs.isSimilarProductsIntent()) ? null : sp.tradeoffNote(),
                            sp.materialIntegrityNote()
                    ));
                }
            }
        }

        boolean replacedExcludedOrEmptySimilar = false;
        if (prefs.isSimilarProductsIntent() && !ctx.topCandidates().isEmpty()) {
            boolean geminiReturnedZeroValid = hydratedSuggestions.isEmpty();
            if (geminiReturnedZeroValid || (hydratedSuggestions.size() < 2 && ctx.topCandidates().size() >= 2)) {
                replacedExcludedOrEmptySimilar = geminiReturnedZeroValid;
                for (ScoredProduct sp : ctx.topCandidates()) {
                    if (hydratedSuggestions.size() >= 4) break;
                    String pidUpper = sp.product().id().toUpperCase(Locale.ROOT);
                    if (excludedIds.contains(pidUpper) || !seenIds.add(pidUpper)) continue;
                    hydratedSuggestions.add(sp.product());
                    recommendedItems.add(toSimilarItem(sp));
                }
            }
        }

        // Only auto-hydrate top scored candidates if Gemini attempted IDs during PRODUCT_DISCOVERY and all were invalid
        if (hydratedSuggestions.isEmpty()
                && !output.selectedProductIds().isEmpty()
                && prefs.intent() == ChatIntent.PRODUCT_DISCOVERY
                && !ctx.topCandidates().isEmpty()) {
            for (ScoredProduct sp : ctx.topCandidates().stream().limit(3).toList()) {
                hydratedSuggestions.add(sp.product());
                recommendedItems.add(toRecommendedItem(sp));
            }
        }

        String finalReply = output.reply();
        if (prefs.isSimilarProductsIntent() && replacedExcludedOrEmptySimilar && !hydratedSuggestions.isEmpty()) {
            finalReply = buildSimilarReplyText(
                    prefs,
                    refProduct,
                    recommendedItems
            );
        } else if (prefs.isSimilarProductsIntent() && hydratedSuggestions.isEmpty() && !output.selectedProductIds().isEmpty()) {
            String targetCat = prefs.category() != null
                    ? prefs.category()
                    : (refProduct != null ? refProduct.category() : "catalogue");
            String refLabel = refProduct != null
                    ? (" besides **" + refProduct.name() + " (" + refProduct.id() + ")**")
                    : "";
            finalReply = "I checked all available **" + targetCat + "** in the JewelWise catalogue and could not find other alternatives matching those filters"
                    + refLabel + ". Try widening your budget or removing a material filter to view more "
                    + targetCat.toLowerCase(Locale.ROOT) + ".";
        }

        List<ChatResponse.QuickLink> quickLinks = buildQuickLinks(prefs, hydratedSuggestions);
        List<String> followUps = !output.followUpPrompts().isEmpty()
                ? output.followUpPrompts()
                : defaultFollowUps(prefs, hydratedSuggestions);

        return new ChatResponse(
                finalReply,
                hydratedSuggestions,
                quickLinks,
                "gemini",
                geminiResult.modelUsed(),
                recommendedItems,
                output.tradeoffSummary(),
                followUps,
                null,
                prefs.intent().name(),
                prefs.referenceProductId()
        );
    }

    private ChatResponse buildFallbackResponse(
            String msg,
            ChatCatalogueService.CatalogueContext ctx,
            GeminiService.GeminiResult geminiResult
    ) {
        String lower = msg.toLowerCase(Locale.ROOT);
        ChatCatalogueService.ExtractedPreferences prefs = ctx.preferences();
        String safeNotice = geminiResult.status() == GeminiService.Status.NOT_CONFIGURED
                ? "Instant catalogue assistant active (structured guide — not generated by live Gemini AI)."
                : geminiResult.userSafeNotice();

        // 1. Explicit comparison intent MUST be handled before any single-material search
        if (prefs.isComparisonIntent()) {
            return buildComparisonFallbackResponse(msg, ctx, safeNotice);
        }

        // 2. Explicit SIMILAR_PRODUCTS intent MUST be handled BEFORE single-product ID lookup
        if (prefs.isSimilarProductsIntent()) {
            return buildSimilarProductsFallbackResponse(ctx, safeNotice);
        }

        // 3. Direct Product ID lookup (when not comparing IDs or searching for similar items)
        if (!prefs.explicitProductIds().isEmpty()) {
            String pid = prefs.explicitProductIds().get(0);
            ScoredProduct sp = ctx.allProductsById().get(pid.toUpperCase(Locale.ROOT));
            if (sp != null) {
                ProductResponse p = sp.product();
                return new ChatResponse(
                        formatProductSummary(p, sp.materialIntegrityNote()),
                        List.of(p),
                        List.of(
                                new ChatResponse.QuickLink("Browse " + p.category(), "shop.html?category=" + encode(p.category())),
                                new ChatResponse.QuickLink("Compare in Finder", "recommend.html")
                        ),
                        "fallback",
                        "catalogue-fallback",
                        List.of(toRecommendedItem(sp)),
                        null,
                        List.of("Show similar " + p.category().toLowerCase(Locale.ROOT), "Does " + p.id() + " qualify for free delivery?"),
                        safeNotice,
                        prefs.intent().name(),
                        p.id()
                );
            }
        }

        // 3. Greeting / Help
        if (prefs.intent() == ChatIntent.GREETING
                || (lower.matches("^(hi|hello|hey|namaste|good morning|good evening|good afternoon|help|start)[!.,?\\s]*$") && lower.length() < 34)) {
            return new ChatResponse(
                    "Hello! I am the JewelWise Jewellery Assistant. I can answer general jewellery questions (gold karats, diamonds, gemstones, silver tarnish, care & buying tips), explain how JewelWise works, compare metals honestly, or search our 70-piece catalogue. Try asking: \"Why is platinum costlier than silver?\", \"What are the 4Cs of diamonds?\", or \"How do I get recommendations on JewelWise?\"",
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("Browse All 70 Pieces", "shop.html"),
                            new ChatResponse.QuickLink("Find My Jewellery", "recommend.html"),
                            new ChatResponse.QuickLink("About JewelWise", "about.html")
                    ),
                    "fallback",
                    "catalogue-fallback",
                    List.of(),
                    null,
                    List.of(
                            "Why is platinum costlier than silver?",
                            "How do I get recommendations on JewelWise?",
                            "Gold rings under ₹15,000"
                    ),
                    safeNotice
            );
        }

        // 4. Structured Knowledge, Care, Buying Advice & JewelWise Help Centre
        if (prefs.intent() == ChatIntent.JEWELLERY_KNOWLEDGE
                || prefs.intent() == ChatIntent.JEWELLERY_CARE
                || prefs.intent() == ChatIntent.BUYING_ADVICE
                || prefs.intent() == ChatIntent.JEWELWISE_HELP) {
            Optional<JewelleryKnowledgeService.KnowledgeAnswer> answerOpt =
                    knowledgeService.findBestAnswer(msg, prefs.intent());
            if (answerOpt.isPresent()) {
                JewelleryKnowledgeService.KnowledgeAnswer ka = answerOpt.get();
                return new ChatResponse(
                        ka.reply(),
                        List.of(),
                        ka.quickLinks(),
                        "fallback",
                        "catalogue-fallback",
                        List.of(),
                        ka.tradeoffSummary(),
                        ka.followUpPrompts(),
                        safeNotice
                );
            }
            if (prefs.intent() == ChatIntent.JEWELLERY_CARE && !prefs.materialsMentioned().isEmpty()) {
                String curMaterial = prefs.materialsMentioned().get(0);
                return new ChatResponse(
                        explainMaterialOverview(curMaterial),
                        List.of(),
                        List.of(new ChatResponse.QuickLink("Browse " + curMaterial + " in Shop", "shop.html?q=" + encode(curMaterial))),
                        "fallback",
                        "catalogue-fallback",
                        List.of(),
                        null,
                        List.of("How do I clean sterling silver?", "How do I clean my diamond ring?", "Why does silver tarnish?"),
                        safeNotice
                );
            }
            return knowledgeService.buildClarificationResponse(msg, prefs.intent(), safeNotice);
        }

        // 5. Trade-off / Recommendation methodology questions (without an explicit Help Centre topic match)
        if (catalogueService.containsAny(lower, "trade-off", "trade-offs", "tradeoff", "tradeoffs", "trade off", "trade offs", "how does jewelwise work", "scoring", "match score")
                && !prefs.hasActiveScoringCriteria()) {
            return new ChatResponse(
                    "JewelWise evaluates every piece across 5 weighted criteria: Budget (30%), Category (25%), Material (20%), Outfit (15%), and Usage Type (10%).\n"
                            + "• Exact Match (100%): satisfies all active preferences.\n"
                            + "• Close Match (70–99%): meets most criteria with minor compromises (e.g., slight budget stretch or related category like Ring ↔ Band).\n"
                            + "• Alternative (<70%): stays visible so you can compare trade-offs honestly instead of seeing zero results. Leave secondary fields on \"Any\" in Find Jewellery to focus scoring on your top priorities.",
                    List.of(),
                    List.of(new ChatResponse.QuickLink("Open Preference Finder", "recommend.html")),
                    "fallback",
                    "catalogue-fallback",
                    List.of(),
                    "Budget carries the highest weight (30%), followed by Category (25%) and Material (20%).",
                    List.of("How do I get better recommendations?", "Gold rings under ₹15,000"),
                    safeNotice
            );
        }

        // 6. Delivery / Cart / Payment questions
        if (catalogueService.containsAny(lower, "delivery", "shipping", "cod", "cash on delivery", "payment", "pay")) {
            return new ChatResponse(
                    "JewelWise offers free insured delivery on orders of ₹2,000 or more (₹99 standard delivery below ₹2,000). At checkout, you can test our simulated academic payment flow with UPI, Card, NetBanking, or Cash on Delivery—no real financial transaction occurs.",
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("View Cart", "cart.html"),
                            new ChatResponse.QuickLink("Browse Catalogue", "shop.html")
                    ),
                    "fallback",
                    "catalogue-fallback",
                    List.of(),
                    null,
                    List.of("Show pieces above ₹2,000", "Gift necklaces under ₹3,000"),
                    safeNotice
            );
        }

        // 7. Single-material care / overview question (not product search, not comparison)
        if (prefs.intent() == ChatIntent.GENERAL_CONVERSATION && !prefs.materialsMentioned().isEmpty()) {
            String curMaterial = prefs.materialsMentioned().get(0);
            return new ChatResponse(
                    explainMaterialOverview(curMaterial),
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("Browse " + curMaterial + " in Shop", "shop.html?q=" + encode(curMaterial)),
                            new ChatResponse.QuickLink("Match by Preferences", "recommend.html")
                    ),
                    "fallback",
                    "catalogue-fallback",
                    List.of(),
                    null,
                    List.of("Compare " + curMaterial.toLowerCase(Locale.ROOT) + " and gold", "Show " + curMaterial.toLowerCase(Locale.ROOT) + " rings"),
                    safeNotice
            );
        }

        // 8. General knowledge match even when a question arrived as GENERAL_CONVERSATION
        if (prefs.intent() == ChatIntent.GENERAL_CONVERSATION) {
            Optional<JewelleryKnowledgeService.KnowledgeAnswer> answerOpt =
                    knowledgeService.findBestAnswer(msg, prefs.intent());
            if (answerOpt.isPresent()) {
                JewelleryKnowledgeService.KnowledgeAnswer ka = answerOpt.get();
                return new ChatResponse(
                        ka.reply(),
                        List.of(),
                        ka.quickLinks(),
                        "fallback",
                        "catalogue-fallback",
                        List.of(),
                        ka.tradeoffSummary(),
                        ka.followUpPrompts(),
                        safeNotice
                );
            }
        }

        // 7. Categories overview
        if (catalogueService.containsAny(lower, "categories", "what do you sell", "what types", "catalogue", "how many products")
                && prefs.category() == null && prefs.material() == null) {
            return new ChatResponse(
                    "Our database catalogue has exactly 70 pieces—10 items in each of 7 categories: Rings, Bands, Necklaces, Earrings, Bracelets, Chains, and Pendants. Prices range from ₹"
                            + ctx.metadata().getOrDefault("minPrice", 499) + " to ₹"
                            + ctx.metadata().getOrDefault("maxPrice", 40361) + ".",
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("Rings", "shop.html?category=ring"),
                            new ChatResponse.QuickLink("Necklaces", "shop.html?category=necklace"),
                            new ChatResponse.QuickLink("Earrings", "shop.html?category=earring"),
                            new ChatResponse.QuickLink("Bracelets", "shop.html?category=bracelet")
                    ),
                    "fallback",
                    "catalogue-fallback",
                    List.of(),
                    null,
                    List.of("Show bestselling pendants", "Show earrings under ₹1,500"),
                    safeNotice
            );
        }

        // 8. Query real MySQL catalogue with exact discovery filters first
        List<ProductResponse> strictMatches = List.of();
        if (prefs.intent() == ChatIntent.PRODUCT_DISCOVERY
                && (prefs.hasActiveScoringCriteria() || prefs.audience() != null || prefs.minBudget() != null)) {
            String sort = prefs.luxuryRequested() ? "price_desc" : "price_asc";
            strictMatches = products.search(
                    null,
                    prefs.category(),
                    prefs.material(),
                    prefs.outfit(),
                    prefs.type(),
                    prefs.audience(),
                    prefs.minBudget(),
                    prefs.maxBudget(),
                    sort
            );
            if (prefs.solidGoldRequested() && !strictMatches.isEmpty()) {
                strictMatches = strictMatches.stream().filter(catalogueService::isSolidGold).toList();
            }
        }

        String personalPrefix = buildPersonalizationPrefix(ctx);

        if (!strictMatches.isEmpty()) {
            List<ProductResponse> top = strictMatches.stream().limit(4).toList();
            List<ChatResponse.RecommendedItem> recItems = top.stream()
                    .map(p -> toRecommendedItem(catalogueService.evaluateProduct(prefs, p)))
                    .toList();

            StringBuilder reply = new StringBuilder();
            if (!personalPrefix.isEmpty()) {
                reply.append(personalPrefix);
            }
            if (strictMatches.size() == 1) {
                ScoredProduct sp = catalogueService.evaluateProduct(prefs, strictMatches.get(0));
                reply.append(formatProductSummary(strictMatches.get(0), sp.materialIntegrityNote()));
            } else {
                reply.append("I found ").append(strictMatches.size()).append(" matching piece")
                        .append(strictMatches.size() > 1 ? "s" : "")
                        .append(" in the JewelWise catalogue");
                if (prefs.maxBudget() != null) {
                    reply.append(" within ₹").append(catalogueService.formatInr(prefs.maxBudget()));
                }
                reply.append(". Here ").append(top.size() == 1 ? "is the top match" : "are the top " + top.size() + " matches").append(":");
            }

            return new ChatResponse(
                    reply.toString(),
                    top,
                    buildQuickLinks(prefs, top),
                    "fallback",
                    "catalogue-fallback",
                    recItems,
                    null,
                    defaultFollowUps(prefs, top),
                    safeNotice
            );
        }

        // 9. Scored trade-off alternatives
        List<ScoredProduct> ranked = ctx.topCandidates().stream().limit(3).toList();
        if (prefs.hasActiveScoringCriteria() && !ranked.isEmpty()) {
            List<ProductResponse> rankedProducts = ranked.stream().map(ScoredProduct::product).toList();
            List<ChatResponse.RecommendedItem> recItems = ranked.stream().map(this::toRecommendedItem).toList();
            String tradeoffLead = ranked.stream()
                    .map(ScoredProduct::tradeoffNote)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse("Minor compromise on one preference criterion.");

            String advice = personalPrefix
                    + "No single piece satisfied every constraint simultaneously, so I ranked the closest options using JewelWise's weighted scoring (Budget 30%, Category 25%, Material 20%, Outfit 15%, Type 10%). "
                    + "Key trade-off: " + tradeoffLead;

            return new ChatResponse(
                    advice,
                    rankedProducts,
                    List.of(new ChatResponse.QuickLink("Compare Alternatives in Finder", "recommend.html")),
                    "fallback",
                    "catalogue-fallback",
                    recItems,
                    tradeoffLead,
                    List.of("Show under a higher budget", "Any silver alternatives?"),
                    safeNotice
            );
        }

        // 10. Keyword fallback across product names / descriptions (only for PRODUCT_DISCOVERY)
        if (prefs.intent() == ChatIntent.PRODUCT_DISCOVERY && !prefs.searchTokens().isEmpty()) {
            List<ProductResponse> keywordMatches = new ArrayList<>();
            for (ScoredProduct sp : ctx.topCandidates()) {
                ProductResponse p = sp.product();
                String hay = (p.name() + " " + p.category() + " " + p.finish() + " " + p.description()).toLowerCase(Locale.ROOT);
                if (prefs.searchTokens().stream().anyMatch(hay::contains)) {
                    keywordMatches.add(p);
                }
                if (keywordMatches.size() >= 3) break;
            }
            if (!keywordMatches.isEmpty()) {
                List<ChatResponse.RecommendedItem> recItems = keywordMatches.stream()
                        .map(p -> toRecommendedItem(catalogueService.evaluateProduct(prefs, p)))
                        .toList();
                return new ChatResponse(
                        personalPrefix + "Here are the closest pieces from our 70-item JewelWise catalogue matching your request:",
                        keywordMatches,
                        buildQuickLinks(prefs, keywordMatches),
                        "fallback",
                        "catalogue-fallback",
                        recItems,
                        null,
                        defaultFollowUps(prefs, keywordMatches),
                        safeNotice
                );
            }
        }

        return new ChatResponse(
                "I couldn't pinpoint an exact product for that question, and I never invent catalogue items. You can ask me to compare metals (e.g., \"Compare silver and platinum jewellery\"), explain care or delivery policy, or filter by category and budget like \"Silver earrings under ₹1,500\".",
                List.of(),
                List.of(
                        new ChatResponse.QuickLink("Browse All 70 Products", "shop.html"),
                        new ChatResponse.QuickLink("Find Jewellery", "recommend.html")
                ),
                "fallback",
                "catalogue-fallback",
                List.of(),
                null,
                List.of("Compare silver and platinum jewellery", "Solid gold vs gold-plated?", "Gold rings under ₹15,000"),
                safeNotice
        );
    }

    private ChatResponse buildComparisonFallbackResponse(
            String msg,
            ChatCatalogueService.CatalogueContext ctx,
            String safeNotice
    ) {
        ChatCatalogueService.ExtractedPreferences prefs = ctx.preferences();
        List<String> subjects = prefs.comparisonSubjects();
        List<ScoredProduct> allEvaluated = new ArrayList<>(ctx.allProductsById().values());

        // Handle explicit two-product ID comparison (e.g., RIN-001 vs RIN-002)
        if (prefs.explicitProductIds().size() >= 2) {
            ScoredProduct first = ctx.allProductsById().get(prefs.explicitProductIds().get(0));
            ScoredProduct second = ctx.allProductsById().get(prefs.explicitProductIds().get(1));
            if (first != null && second != null) {
                ProductResponse p1 = first.product();
                ProductResponse p2 = second.product();
                String reply = String.format(
                        "Here is a direct comparison between **%s (%s)** and **%s (%s)** using live JewelWise catalogue records:\n"
                                + "• Price & Category: %s is ₹%s (%s), whereas %s is ₹%s (%s).\n"
                                + "• Material & Construction: %s — %s | %s — %s.\n"
                                + "• Styling & Occasions: %s suits %s; %s suits %s.\n"
                                + "• Note: Weight, dimensions, and purity notes are illustrative specifications from the JewelWise catalogue.",
                        p1.name(), p1.id(), p2.name(), p2.id(),
                        p1.name(), catalogueService.formatInr(p1.price()), p1.category(),
                        p2.name(), catalogueService.formatInr(p2.price()), p2.category(),
                        p1.id(), first.materialIntegrityNote(), p2.id(), second.materialIntegrityNote(),
                        p1.id(), String.join(", ", p1.types()), p2.id(), String.join(", ", p2.types())
                );
                List<ProductResponse> pair = List.of(p1, p2);
                List<ChatResponse.RecommendedItem> items = List.of(toComparisonItem(first), toComparisonItem(second));
                return new ChatResponse(
                        reply, pair, buildQuickLinks(prefs, pair),
                        "fallback", "catalogue-fallback", items,
                        "Side-by-side comparison of " + p1.id() + " and " + p2.id() + ".",
                        List.of("Which suits daily wear better?", "Show similar " + p1.category().toLowerCase(Locale.ROOT)),
                        safeNotice
                );
            }
        }

        // Material Comparison preserving exact order of Subject 1 and Subject 2
        if (subjects.size() >= 2) {
            String firstSubject = subjects.get(0);
            String secondSubject = subjects.get(1);

            List<ScoredProduct> firstExamples = catalogueService.selectSubjectRepresentatives(allEvaluated, firstSubject, prefs, 2);
            List<ScoredProduct> secondExamples = catalogueService.selectSubjectRepresentatives(allEvaluated, secondSubject, prefs, 2);

            List<ProductResponse> balancedProducts = new ArrayList<>();
            List<ChatResponse.RecommendedItem> balancedItems = new ArrayList<>();
            Set<String> addedIds = new HashSet<>();

            // Interleave/include both sides fairly in preserved user order
            for (ScoredProduct sp : firstExamples) {
                if (addedIds.add(sp.product().id())) {
                    balancedProducts.add(sp.product());
                    balancedItems.add(toComparisonItem(sp));
                }
            }
            for (ScoredProduct sp : secondExamples) {
                if (addedIds.add(sp.product().id())) {
                    balancedProducts.add(sp.product());
                    balancedItems.add(toComparisonItem(sp));
                }
            }

            String reply = buildDualMaterialComparisonText(firstSubject, secondSubject, prefs, allEvaluated, firstExamples, secondExamples);
            return new ChatResponse(
                    reply,
                    balancedProducts,
                    buildComparisonQuickLinks(firstSubject, secondSubject),
                    "fallback",
                    "catalogue-fallback",
                    balancedItems,
                    "Preserved dual-sided comparison of " + firstSubject + " vs. " + secondSubject + " (general jewellery properties + JewelWise catalogue records).",
                    defaultFollowUps(prefs, balancedProducts),
                    safeNotice
            );
        }

        // General category / single-axis comparison fallback
        String focus = subjects.isEmpty() ? (prefs.category() != null ? prefs.category() : "your options") : String.join(" vs. ", subjects);
        return new ChatResponse(
                "To compare **" + focus + "**, consider daily durability, tarnish resistance, comfort/weight, and price tier. General rule: 950 solid platinum and 14K/18K solid gold withstand everyday wear best; 925 sterling silver offers classic everyday value with light anti-tarnish care; gold-plated and platinum-clad pieces deliver luxury looks at accessible prices with a thinner surface layer. Ask e.g. \"Compare silver and platinum jewellery\" or \"Compare rings and bands\" for a full breakdown.",
                List.of(),
                buildQuickLinks(prefs, List.of()),
                "fallback",
                "catalogue-fallback",
                List.of(),
                null,
                List.of("Compare silver and platinum jewellery", "Compare solid gold and gold-plated jewellery"),
                safeNotice
        );
    }

    private String buildDualMaterialComparisonText(
            String s1,
            String s2,
            ChatCatalogueService.ExtractedPreferences prefs,
            List<ScoredProduct> allEvaluated,
            List<ScoredProduct> s1Examples,
            List<ScoredProduct> s2Examples
    ) {
        String key = normalizePairKey(s1, s2);
        StringBuilder sb = new StringBuilder();
        sb.append("Comparing **").append(s1).append("** vs. **").append(s2).append("**");
        if (prefs.type() != null) {
            sb.append(" (focus: ").append(prefs.type()).append(")");
        }
        sb.append(":\n\n");

        sb.append("General Jewellery Material Differences:\n");
        switch (key) {
            case "Platinum|Silver" -> {
                sb.append("• **Appearance:** Both offer cool white-metal elegance. Silver has a bright, reflective mirror-white gleam (or vintage oxidised finish), whereas Platinum has a deeper, subtle cool grey-white lustre.\n");
                sb.append("• **Durability:** Platinum is denser and far more resistant to denting and prong wear than softer 925 sterling silver; platinum scratches displace metal lightly into a natural patina rather than wearing away.\n");
                sb.append("• **Tarnishing & Maintenance:** 950 platinum does not tarnish and needs minimal upkeep (soapy water rinse). 925 silver reacts with air/humidity over time and needs airtight dry storage and occasional gentle polishing.\n");
                sb.append("• **Weight & Comfort:** Platinum feels noticeably heavier and substantial on the hand; 925 silver feels much lighter for long-wear earrings or bracelets.\n");
                sb.append("• **Price & Best Fit:** Choose **").append("Silver".equals(s1) ? s1 : s2).append("** for affordable everyday versatility and lighter pieces; choose **").append("Platinum".equals(s1) ? s1 : s2).append("** for heavy-duty daily wear, sensitive skin (naturally hypoallergenic), and long-term heirloom durability.\n");
            }
            case "Gold-Plated|Solid Gold" -> {
                sb.append("• **Appearance:** Visually similar warm yellow or rose gold tones when new; 14K/18K/22K solid gold retains its colour permanently through the metal core, while gold-plated has a thin electroplated gold surface layer.\n");
                sb.append("• **Durability & Tarnishing:** Solid gold does not flake or peel and resists water, sweat, and daily friction. Gold-plated brass/alloy eventually wears thin if exposed to water, perfume, or heavy abrasion.\n");
                sb.append("• **Weight & Maintenance:** Solid gold feels naturally denser and requires only mild soapy cleaning; gold-plated needs dry storage and keeping away from moisture and sprays.\n");
                sb.append("• **Price & Best Fit:** Solid gold carries a much higher heirloom price tier for daily wear rings/bands; gold-plated lets you enjoy sculptural chains, necklaces, and trend pieces affordably for occasional or careful everyday styling.\n");
            }
            case "Gold|Silver" -> {
                sb.append("• **Appearance:** Gold brings warm yellow or blush rose richness (or white gold tones), while 925 silver delivers crisp, cool grey-white brilliance.\n");
                sb.append("• **Durability & Tarnishing:** Solid gold (especially 14K/18K) resists tarnishing and holds stones securely for daily wear; 925 silver is softer and tarnishes naturally if left in humid air.\n");
                sb.append("• **Price & Best Fit:** 925 silver and gold-plated pieces offer budget-friendly everyday options, while solid gold is best for heirloom rings, bridal gifts, and zero-tarnish daily wear.\n");
            }
            case "Gold|Platinum" -> {
                sb.append("• **Appearance:** Gold offers classic warm yellow/rose hues (requiring rhodium replating if white gold), while Platinum stays naturally cool grey-white forever.\n");
                sb.append("• **Durability & Weight:** Platinum is denser and heavier than gold and holds setting prongs longer without metal loss; 14K/18K solid gold is lighter and slightly harder against surface scuffs.\n");
                sb.append("• **Price & Best Fit:** Solid gold suits buyers wanting warm hues and varied price points (or affordable plated fashion); solid 950 platinum suits buyers prioritizing hypoallergenic cool-white permanence.\n");
            }
            case "Platinum-Clad / Bonded Silver|Solid Platinum" -> {
                sb.append("• **Construction & Durability:** Solid 950 Platinum is solid precious metal throughout and stands up to decades of heavy wear and resizing. Platinum-clad or platinum-bonded 925 silver bonds a durable 950 platinum outer layer onto a sterling silver core—so you get platinum's cool-white tarnish-resistant surface at lower weight and mid-tier pricing, without the density of solid platinum.\n");
                sb.append("• **Price & Best Fit:** Choose Platinum-Clad/Bonded Silver for budget-conscious everyday white-metal style; choose Solid 950 Platinum for heirloom solitaire rings and lifetime resizing durability.\n");
            }
            case "Diamond/Stones|Pearl" -> {
                sb.append("• **Appearance:** Pearls give a soft, creamy iridescent glow ideal for ethnic and office grace; Diamond/Stones (rubies, emeralds, zircons, kundan) deliver crisp, high-flash brilliance for festive and eveningwear.\n");
                sb.append("• **Durability & Care:** Hard crystalline stones tolerate routine wear well, while organic freshwater pearls are soft (Mohs ~2.5–4.5) and must be put on after perfume/cosmetics and wiped dry.\n");
            }
            default -> {
                sb.append(describeGenericMaterialBullet(s1)).append("\n");
                sb.append(describeGenericMaterialBullet(s2)).append("\n");
            }
        }

        sb.append("\n**In the JewelWise Catalogue** (records below include illustrative specifications):\n");
        sb.append("• **").append(s1).append(":** ").append(summarizeCatalogueSubjectFacts(s1, allEvaluated, s1Examples)).append("\n");
        sb.append("• **").append(s2).append(":** ").append(summarizeCatalogueSubjectFacts(s2, allEvaluated, s2Examples));

        return sb.toString();
    }

    private String describeGenericMaterialBullet(String subject) {
        return switch (subject) {
            case "Silver" -> "• **Silver:** Bright cool white shine, lightweight, budget-friendly, best stored dry to prevent natural tarnishing.";
            case "Platinum", "Solid Platinum" -> "• **Platinum:** Naturally cool grey-white, heavy/dense, hypoallergenic, non-tarnishing, and built for everyday durability.";
            case "Platinum-Clad / Bonded Silver" -> "• **Platinum-Clad / Bonded Silver:** 950 platinum exterior over a 925 silver core—tarnish-resistant cool white sheen at a lighter weight and mid-tier price.";
            case "Gold", "Solid Gold" -> "• **Solid Gold:** 14K/18K/22K solid gold alloy that resists tarnish and suits daily heirloom wear.";
            case "Gold-Plated" -> "• **Gold-Plated:** Affordable gold-tone layer over brass/alloy (not solid gold); needs gentle dry care.";
            case "Pearl" -> "• **Pearl:** Soft creamy luminescence suited to ethnic and formal looks; keep away from perfume and water.";
            case "Diamond/Stones" -> "• **Diamond/Stones:** High sparkle and colour variety for partywear, festive looks, and statement silhouettes.";
            default -> "• **" + subject + ":** Evaluated by comfort, finish longevity, maintenance needs, and budget fit.";
        };
    }

    private String summarizeCatalogueSubjectFacts(
            String subject,
            List<ScoredProduct> allEvaluated,
            List<ScoredProduct> picked
    ) {
        List<ScoredProduct> matches = allEvaluated.stream()
                .filter(sp -> catalogueService.matchesSubject(sp.product(), subject))
                .toList();
        if (matches.isEmpty()) {
            return "No direct catalogue records match this filter; guidance above reflects general jewellery standards.";
        }
        BigDecimalSummary priceStats = summarizePrices(matches);
        StringBuilder sb = new StringBuilder();
        sb.append(matches.size()).append(" piece").append(matches.size() > 1 ? "s" : "")
                .append(" (₹").append(catalogueService.formatInr(priceStats.min))
                .append("–₹").append(catalogueService.formatInr(priceStats.max)).append("). ");

        if ("Platinum".equals(subject)) {
            long solidCount = matches.stream().filter(sp -> catalogueService.isSolidPlatinum(sp.product())).count();
            long nonSolidCount = matches.size() - solidCount;
            if (solidCount > 0 && nonSolidCount > 0) {
                sb.append("Important distinction: ").append(solidCount)
                        .append(" item is solid 950 platinum while ").append(nonSolidCount)
                        .append(" items are platinum-clad 925 silver, platinum-bonded 925 silver, or platinum-sleeved cores (not full solid platinum). ");
            }
        } else if ("Gold".equals(subject)) {
            long solidCount = matches.stream().filter(ScoredProduct::solidGold).count();
            long platedCount = matches.size() - solidCount;
            if (solidCount > 0 && platedCount > 0) {
                sb.append("Includes ").append(solidCount).append(" solid gold pieces (14K/18K/22K) and ")
                        .append(platedCount).append(" gold-plated brass/alloy pieces (not solid gold). ");
            }
        }

        if (!picked.isEmpty()) {
            List<String> cites = new ArrayList<>();
            for (ScoredProduct sp : picked.stream().limit(2).toList()) {
                ProductResponse p = sp.product();
                cites.add(p.name() + " [" + p.id() + ", ₹" + catalogueService.formatInr(p.price()) + ", " + sp.materialIntegrityNote() + "]");
            }
            sb.append("Examples: ").append(String.join("; ", cites)).append(".");
        }
        return sb.toString();
    }

    private record BigDecimalSummary(java.math.BigDecimal min, java.math.BigDecimal max) {}

    private BigDecimalSummary summarizePrices(List<ScoredProduct> items) {
        java.math.BigDecimal min = items.get(0).product().price();
        java.math.BigDecimal max = min;
        for (ScoredProduct sp : items) {
            var price = sp.product().price();
            if (price.compareTo(min) < 0) min = price;
            if (price.compareTo(max) > 0) max = price;
        }
        return new BigDecimalSummary(min, max);
    }

    private String normalizePairKey(String a, String b) {
        List<String> pair = new ArrayList<>(List.of(a, b));
        pair.sort(String::compareTo);
        return pair.get(0) + "|" + pair.get(1);
    }

    private ChatResponse buildSimilarProductsFallbackResponse(
            ChatCatalogueService.CatalogueContext ctx,
            String safeNotice
    ) {
        ChatCatalogueService.ExtractedPreferences prefs = ctx.preferences();
        String refId = prefs.referenceProductId();
        ScoredProduct refSp = refId != null ? ctx.allProductsById().get(refId.toUpperCase(Locale.ROOT)) : null;
        ProductResponse refProduct = refSp != null ? refSp.product() : null;

        // If the user explicitly asked for a product ID that doesn't exist in the catalogue
        if (!prefs.explicitProductIds().isEmpty() && refProduct == null) {
            String unknownId = prefs.explicitProductIds().get(0);
            return new ChatResponse(
                    "I couldn't find a product with ID **" + unknownId + "** in our 70-piece JewelWise catalogue. Please check the product ID or name (for example, `NEC-001` or `Golden Halo Necklace`) and I will show similar pieces.",
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("Browse Full Catalogue", "shop.html"),
                            new ChatResponse.QuickLink("Find Jewellery", "recommend.html")
                    ),
                    "fallback",
                    "catalogue-fallback",
                    List.of(),
                    null,
                    List.of("Show similar necklaces to NEC-001", "Browse rings under ₹15,000"),
                    safeNotice,
                    ChatIntent.SIMILAR_PRODUCTS.name(),
                    null
            );
        }

        String targetCategory = prefs.category() != null
                ? prefs.category()
                : (refProduct != null ? refProduct.category() : null);

        // Neither a prior reference product nor a target category was supplied -> ask a brief clarifying question
        if (refProduct == null && targetCategory == null) {
            return new ChatResponse(
                    "Which piece or category would you like similar alternatives for? You can share a product name, a Product ID (such as `NEC-001` or `RIN-005`), or ask for a category like **\"Show similar necklaces\"**.",
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("Browse All 70 Pieces", "shop.html"),
                            new ChatResponse.QuickLink("Find My Jewellery", "recommend.html")
                    ),
                    "fallback",
                    "catalogue-fallback",
                    List.of(),
                    null,
                    List.of("Show similar necklaces to NEC-001", "Gold rings under ₹15,000"),
                    safeNotice,
                    ChatIntent.SIMILAR_PRODUCTS.name(),
                    null
            );
        }

        List<ScoredProduct> topSimilar = ctx.topCandidates().stream().limit(4).toList();
        if (topSimilar.isEmpty()) {
            String catLabel = targetCategory != null ? targetCategory : "catalogue";
            String refLabel = refProduct != null ? (" besides **" + refProduct.name() + " (" + refProduct.id() + ")**") : "";
            return new ChatResponse(
                    "I checked all available **" + catLabel + "** in the JewelWise catalogue and could not find other alternatives matching those filters" + refLabel + ". Try removing a strict budget or material filter, or browse the full " + catLabel.toLowerCase(Locale.ROOT) + " collection.",
                    List.of(),
                    buildQuickLinks(prefs, List.of()),
                    "fallback",
                    "catalogue-fallback",
                    List.of(),
                    null,
                    targetCategory != null
                            ? List.of("Show all " + targetCategory.toLowerCase(Locale.ROOT), "Compare silver and platinum jewellery")
                            : List.of("Browse all 70 pieces", "Gold rings under ₹15,000"),
                    safeNotice,
                    ChatIntent.SIMILAR_PRODUCTS.name(),
                    refId
            );
        }

        List<ProductResponse> productsList = topSimilar.stream().map(ScoredProduct::product).toList();
        List<ChatResponse.RecommendedItem> items = topSimilar.stream().map(this::toSimilarItem).toList();
        String reply = buildSimilarReplyText(prefs, refProduct, items);

        List<String> followUps = new ArrayList<>();
        if (refProduct != null && !productsList.isEmpty()) {
            followUps.add("Compare " + refProduct.id() + " vs " + productsList.get(0).id());
        } else if (productsList.size() >= 2) {
            followUps.add("Compare " + productsList.get(0).id() + " vs " + productsList.get(1).id());
        }
        String catLower = targetCategory != null ? targetCategory.toLowerCase(Locale.ROOT) : "pieces";
        if (prefs.material() == null) {
            followUps.add("Show similar " + catLower + " in 925 Silver");
        }
        followUps.add("Which of these suit daily wear?");

        return new ChatResponse(
                reply,
                productsList,
                buildQuickLinks(prefs, productsList),
                "fallback",
                "catalogue-fallback",
                items,
                null,
                followUps.stream().limit(3).toList(),
                safeNotice,
                ChatIntent.SIMILAR_PRODUCTS.name(),
                refId
        );
    }

    private String buildSimilarReplyText(
            ChatCatalogueService.ExtractedPreferences prefs,
            ProductResponse refProduct,
            List<ChatResponse.RecommendedItem> items
    ) {
        String catLabel = prefs.category() != null
                ? prefs.category().toLowerCase(Locale.ROOT)
                : (refProduct != null ? refProduct.category().toLowerCase(Locale.ROOT) : "pieces");

        StringBuilder sb = new StringBuilder();
        if (refProduct != null) {
            sb.append("Here ").append(items.size() == 1 ? "is 1 similar " : "are " + items.size() + " similar ")
                    .append(catLabel)
                    .append(" to **").append(refProduct.name()).append(" (").append(refProduct.id()).append(")** ")
                    .append("(excluding ").append(refProduct.id()).append("), ranked by material, finish, design style, occasion fit, and price:\n");
        } else {
            sb.append("Here are ").append(items.size()).append(" ").append(catLabel)
                    .append(" from the JewelWise catalogue across styles and price tiers—share an item ID or name for closer alternatives:\n");
        }

        for (ChatResponse.RecommendedItem item : items) {
            ProductResponse p = item.product();
            sb.append("• **").append(p.name()).append(" (").append(p.id()).append(")** — ₹")
                    .append(catalogueService.formatInr(p.price()))
                    .append(" (").append(item.materialIntegrityNote()).append(")");
            if (item.reason() != null && !item.reason().isBlank()) {
                sb.append(": ").append(item.reason());
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    private ChatResponse.RecommendedItem toRecommendedItem(ScoredProduct sp) {
        return new ChatResponse.RecommendedItem(
                sp.product(),
                sp.matchScore(),
                sp.matchTier(),
                sp.tierLabel(),
                sp.rationale(),
                sp.tradeoffNote(),
                sp.materialIntegrityNote()
        );
    }

    private ChatResponse.RecommendedItem toSimilarItem(ScoredProduct sp) {
        return new ChatResponse.RecommendedItem(
                sp.product(),
                null,
                "similar",
                "Similar Alternative",
                sp.rationale(),
                null,
                sp.materialIntegrityNote()
        );
    }

    private ChatResponse.RecommendedItem toComparisonItem(ScoredProduct sp) {
        return new ChatResponse.RecommendedItem(
                sp.product(),
                null,
                "comparison",
                "Comparison Example",
                sp.rationale(),
                null,
                sp.materialIntegrityNote()
        );
    }

    private List<ChatResponse.QuickLink> buildComparisonQuickLinks(String s1, String s2) {
        String q1 = catalogueService.toBaseMaterial(s1);
        String q2 = catalogueService.toBaseMaterial(s2);
        List<ChatResponse.QuickLink> links = new ArrayList<>();
        if (q1 != null) {
            links.add(new ChatResponse.QuickLink("Browse " + s1, "shop.html?q=" + encode(q1)));
        }
        if (q2 != null && !q2.equals(q1)) {
            links.add(new ChatResponse.QuickLink("Browse " + s2, "shop.html?q=" + encode(q2)));
        }
        links.add(new ChatResponse.QuickLink("Compare in Finder", "recommend.html"));
        return links;
    }

    private List<ChatResponse.QuickLink> buildQuickLinks(
            ChatCatalogueService.ExtractedPreferences prefs,
            List<ProductResponse> items
    ) {
        if (prefs.isComparisonIntent() && prefs.comparisonSubjects().size() >= 2) {
            return buildComparisonQuickLinks(prefs.comparisonSubjects().get(0), prefs.comparisonSubjects().get(1));
        }
        List<ChatResponse.QuickLink> links = new ArrayList<>();
        if (prefs.category() != null) {
            links.add(new ChatResponse.QuickLink("View All " + prefs.category(), "shop.html?category=" + encode(prefs.category())));
        } else if (!items.isEmpty()) {
            String cat = items.get(0).category();
            links.add(new ChatResponse.QuickLink("Browse " + cat, "shop.html?category=" + encode(cat)));
        } else {
            links.add(new ChatResponse.QuickLink("Open Full Shop", "shop.html"));
        }
        links.add(new ChatResponse.QuickLink("Get Trade-off Analysis", "recommend.html"));
        return links;
    }

    private List<String> defaultFollowUps(
            ChatCatalogueService.ExtractedPreferences prefs,
            List<ProductResponse> items
    ) {
        if (prefs.isComparisonIntent() && prefs.comparisonSubjects().size() >= 2) {
            String s1 = prefs.comparisonSubjects().get(0);
            String s2 = prefs.comparisonSubjects().get(1);
            return List.of(
                    "Which is better for daily wear, " + s1.toLowerCase(Locale.ROOT) + " or " + s2.toLowerCase(Locale.ROOT) + "?",
                    "Show " + s1.toLowerCase(Locale.ROOT) + " jewellery",
                    "Show " + s2.toLowerCase(Locale.ROOT) + " jewellery"
            );
        }
        List<String> prompts = new ArrayList<>();
        if (items.size() >= 2) {
            prompts.add("Compare " + items.get(0).id() + " vs " + items.get(1).id());
        }
        if (prefs.material() == null) {
            prompts.add("Compare silver and platinum jewellery");
        } else if (!"Silver".equalsIgnoreCase(prefs.material())) {
            prompts.add("Show similar pieces in 925 Silver");
        }
        prompts.add("Which of these suit office wear?");
        return prompts.stream().limit(3).toList();
    }

    private String formatProductSummary(ProductResponse p, String materialIntegrityNote) {
        return String.format(
                "%s (%s, %s) — %s, finish: %s, priced at ₹%s. %s",
                p.name(),
                p.id(),
                p.category(),
                materialIntegrityNote,
                p.finish() != null ? p.finish() : "Classic",
                catalogueService.formatInr(p.price()),
                p.description()
        );
    }

    private String explainMaterialOverview(String material) {
        return switch (material) {
            case "Gold" -> "Gold pieces in JewelWise include both Hallmarked Solid Gold (14K/18K/22K) for zero-tarnish daily heirloom wear and affordable Gold-Plated brass/alloy finishes (clearly labelled Not Solid Gold). Keep gold-plated items dry and away from perfume.";
            case "Silver" -> "925 Sterling Silver & Oxidised Silver offer crisp, lightweight everyday styling (₹499–₹1,799 in our catalogue). Store silver in an airtight pouch with anti-tarnish protection and wipe dry after wear.";
            case "Platinum" -> "950 Solid Platinum is naturally white, hypoallergenic, high-density, and tarnish-resistant—ideal for sensitive skin and heirloom pieces. JewelWise also carries mid-tier Platinum-Clad 925 Silver and Platinum-Bonded 925 Silver options (platinum exterior over sterling silver, distinct from solid 950 platinum).";
            case "Pearl" -> "Freshwater Pearl adds timeless lustre for ethnic, formal, and workwear looks. Put pearls on after perfume or cosmetics and wipe gently with a soft dry cloth.";
            case "Diamond/Stones" -> "Diamond & Stone pieces (including ruby, emerald, zircon, kundan, and crystal accents) deliver rich brilliance for festive and eveningwear occasions.";
            default -> "JewelWise covers Gold, Silver, Platinum, Pearl, and Diamond/Stones across 70 structured pieces.";
        };
    }

    private String buildPersonalizationPrefix(ChatCatalogueService.CatalogueContext ctx) {
        if (ctx == null || !ctx.personalizedApplied() || ctx.customerProfile() == null) {
            return "";
        }
        CustomerChatProfile profile = ctx.customerProfile();
        if (!profile.recentPurchasedProductIds().isEmpty()) {
            return "Tailored for **" + profile.firstName() + "** (using your saved profile preferences and confirmed order history): ";
        }
        return "Tailored for **" + profile.firstName() + "** (using your saved profile preferences on JewelWise): ";
    }

    private String encode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }
}
