package com.jewelwise.chat;

import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ChatCatalogueService {

    private static final int WEIGHT_BUDGET = 30;
    private static final int WEIGHT_CATEGORY = 25;
    private static final int WEIGHT_MATERIAL = 20;
    private static final int WEIGHT_OUTFIT = 15;
    private static final int WEIGHT_TYPE = 10;

    public enum ChatIntent {
        PRODUCT_DISCOVERY,
        MATERIAL_COMPARISON,
        GENERAL_COMPARISON,
        JEWELLERY_KNOWLEDGE,
        JEWELLERY_CARE,
        BUYING_ADVICE,
        JEWELWISE_HELP,
        GREETING,
        GENERAL_CONVERSATION
    }

    private static final Pattern UNDER_PRICE_PATTERN = Pattern.compile(
            "(?:under|below|less than|max|budget|within|upto|up to|around|till)\\s*(?:rs\\.?|inr|₹)?\\s*(\\d+(?:,\\d+)*)(?:k)?\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern OVER_PRICE_PATTERN = Pattern.compile(
            "(?:above|over|more than|min|at least|starting|from)\\s*(?:rs\\.?|inr|₹)?\\s*(\\d+(?:,\\d+)*)(?:k)?\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern RUPEE_NUMBER_PATTERN = Pattern.compile(
            "(?:rs\\.?|inr|₹)\\s*(\\d+(?:,\\d+)*)(k)?\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PRODUCT_ID_PATTERN = Pattern.compile(
            "\\b(RIN|BAN|NEC|EAR|BRA|CHA|PEN)-(\\d{3})\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PLATED_TERMS_PATTERN = Pattern.compile(
            "\\b(plated|plating|vermeil|electroplated|gold[\\s-]*filled|flash[\\s-]*plated|clad|bonded|sleeved|coat(?:ed|ing)?|gold[\\s-]*tone|platinum[\\s-]*look)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern COMPARISON_PHRASE_PATTERN = Pattern.compile(
            "\\b(compare|comparison|comparing|differences?\\s+between|vs\\.?|versus|pros\\s+(?:and|&)\\s+cons|advantages\\s+and\\s+disadvantages|which\\s+(?:is|one\\s+is|would\\s+be|material\\s+is|metal\\s+is)?\\s*(?:better|best|preferable|stronger|more\\s+durable|suits)|which\\s+should\\s+i\\s+(?:choose|pick|buy|get|go\\s+with)|should\\s+i\\s+(?:choose|pick|buy|get)|is\\s+[a-z0-9\\s-]+\\s+more\\s+[a-z]+\\s+than|(?:better|stronger|heavier|lighter|cheaper|more\\s+durable|more\\s+affordable)\\s+than)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PRODUCT_DISCOVERY_VERBS = Pattern.compile(
            "\\b(show|find|suggest|recommend|browse|search|looking\\s+for|want\\s+to\\s+buy|need\\s+a|give\\s+me|any\\s+(?:rings?|bands?|necklaces?|earrings?|bracelets?|chains?|pendants?)|under|below|within|above)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXPLICIT_PRODUCT_SEARCH_VERBS = Pattern.compile(
            "\\b(show|find|suggest|browse|give\\s+me|want\\s+to\\s+buy|looking\\s+for\\s+(?:a|an|some|gold|silver|platinum|pearl|diamond|rings?|bands?|necklaces?|earrings?|bracelets?|chains?|pendants?))\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CARE_INTENT_PATTERN = Pattern.compile(
            "\\b(clean|cleaning|wash|washing|polish|polishing|store|storing|storage|maintain|maintenance|care\\s+for|care\\s+tips|how\\s+do\\s+i\\s+care|how\\s+to\\s+care|prevent\\s+tarnish|remove\\s+tarnish)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern KNOWLEDGE_QUESTION_PATTERN = Pattern.compile(
            "\\b(why\\s+is|why\\s+are|why\\s+does|why\\s+do|costlier\\s+than|more\\s+expensive\\s+than|pricier\\s+than|how\\s+much\\s+gold|is\\s+white\\s+gold\\s+the\\s+same|are\\s+lab[-\\s]?grown|lab[-\\s]?grown|lab[-\\s]?created|hpht|cvd|4cs|4\\s+cs|four\\s+cs|hallmark|hallmarking|bis\\s+hallmark|huid|18k|22k|24k|14k|karat|karats|moissanite|mohs|vermeil|palladium|rhodium|bezel\\s+setting|prong\\s+setting|pav[eé]|halo\\s+setting|channel\\s+setting|solitaire|choker|jhumka|tennis\\s+bracelet|filigree|kundan|meenkari|terminology|tarnish|tarnishes|tarnishing|turn\\s+black|turning\\s+black)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern KARAT_PURITY_PATTERN = Pattern.compile(
            "\\b(14k|18k|22k|24k|karat|karats|916|750|585|hallmark|hallmarking)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern BUYING_ADVICE_PATTERN = Pattern.compile(
            "\\b(buying\\s+(?:guide|advice|tips|considerations)|budget\\s+planning|plan\\s+(?:a\\s+)?(?:jewellery\\s+|jewelry\\s+|ring\\s+)?budget|what\\s+should\\s+i\\s+consider\\s+when\\s+buying|how\\s+(?:do\\s+i|to)\\s+(?:choose|pick|select|plan)\\b|engagement\\s+ring\\s+(?:tips|advice|guide)|wedding\\s+jewellery\\s+(?:tips|advice|guide)|everyday\\s+jewellery\\s+(?:tips|advice))\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JEWELWISE_HELP_PATTERN = Pattern.compile(
            "\\b(what\\s+does\\s+jewelwise|what\\s+is\\s+jewelwise|about\\s+jewelwise|how\\s+to\\s+use\\s+jewelwise|how\\s+does\\s+jewelwise\\s+work|how\\s+(?:do\\s+i|can\\s+i|to)\\s+get\\s+(?:better\\s+)?recommendations|how\\s+do\\s+recommendations\\s+work|how\\s+does\\s+jewelwise\\s+calculate|how\\s+(?:does\\s+)?(?:recommendation\\s+|match\\s+)?scoring\\s+works?|how\\s+are\\s+(?:recommendations|match\\s+scores)\\s+(?:scored|calculated|ranked)|what\\s+weights\\s+does\\s+jewelwise\\s+use|recommendation\\s+(?:weights|results|tiers)|how\\s+(?:do\\s+i|can\\s+i|to)\\s+(?:use\\s+)?(?:product|shop)\\s+filters|how\\s+(?:do\\s+i|can\\s+i|to)\\s+(?:filter|sort|search)\\s+(?:products|items|jewellery|in\\s+shop)|how\\s+to\\s+search\\s+in\\s+shop|how\\s+(?:do\\s+i|can\\s+i|to)\\s+compare\\s+(?:products|items)|understand\\s+(?:my\\s+)?recommendation\\s+results|recommendations\\s+fail|no\\s+exact\\s+match(?:es)?|chatbot\\s+(?:becomes\\s+)?unavailable|when\\s+(?:the\\s+)?chatbot\\s+becomes\\s+unavailable|when\\s+gemini\\s+is\\s+unavailable|what\\s+(?:if|happens\\s+when|to\\s+do\\s+(?:if|when))\\s+(?:the\\s+)?(?:recommendations?|chatbot|gemini)\\s+(?:fail|fails|is\\s+down|becomes\\s+unavailable|is\\s+unavailable)|existing\\s+application\\s+features|what\\s+features\\s+does\\s+jewelwise|how\\s+(?:do|does)\\s+(?:recommendation\\s+)?trade[-\\s]?offs?\\s+work|explain\\s+(?:recommendation\\s+)?trade[-\\s]?offs?|what\\s+are\\s+(?:recommendation\\s+)?trade[-\\s]?offs?)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final List<SubjectPattern> MATERIAL_SUBJECT_PATTERNS = List.of(
            new SubjectPattern("Solid Gold", "Gold", Pattern.compile(
                    "\\b(?:14k|18k|22k)\\s+solid\\s+gold\\b|\\b(?:solid|pure|real|hallmarked)\\s+gold\\b|\\b(?:14k|18k|22k)\\s+gold\\b",
                    Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Gold-Plated", "Gold", Pattern.compile(
                    "\\bgold[\\s-]*plated\\b|\\bplated\\s+gold\\b|\\bgold[\\s-]*tone\\b|\\bdemi[\\s-]*fine\\s+gold\\b|\\bvermeil\\b|\\bgold[\\s-]*filled\\b|\\bflash[\\s-]*plated\\b",
                    Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Solid Platinum", "Platinum", Pattern.compile(
                    "\\b950\\s+solid\\s+platinum\\b|\\b(?:solid|pure)\\s+platinum\\b",
                    Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Platinum-Clad / Bonded Silver", "Platinum", Pattern.compile(
                    "\\bplatinum[\\s-]*(?:clad|bonded|finish|look|sleeved)(?:\\s+(?:925\\s+)?silver(?:\\s+core)?)?\\b",
                    Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Platinum", "Platinum", Pattern.compile(
                    "\\bplatinum\\b",
                    Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Pearl", "Pearl", Pattern.compile(
                    "\\bfreshwater\\s+pearls?\\b|\\bpearls?\\b",
                    Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Diamond/Stones", "Diamond/Stones", Pattern.compile(
                    "\\bdiamonds?\\b|\\brub(?:y|ies)\\b|\\bemeralds?\\b|\\bzircon\\b|\\bcrystals?\\b|\\bkundan\\b|\\bstones?\\b",
                    Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Silver", "Silver", Pattern.compile(
                    "\\b(?:925\\s+)?sterling\\s+silver\\b|\\boxidised\\s+silver\\b|\\b925\\s+silver\\b|\\bsilver\\b|\\bsterling\\b|\\boxidised\\b",
                    Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Gold", "Gold", Pattern.compile(
                    "\\b(?:rose|yellow|white)\\s+gold\\b|\\bgold\\b",
                    Pattern.CASE_INSENSITIVE))
    );

    private static final List<SubjectPattern> CATEGORY_SUBJECT_PATTERNS = List.of(
            new SubjectPattern("Rings", null, Pattern.compile("\\brings?\\b", Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Bands", null, Pattern.compile("\\bbands?\\b", Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Necklaces", null, Pattern.compile("\\b(?:necklaces?|chokers?)\\b", Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Earrings", null, Pattern.compile("\\b(?:earrings?|studs?|hoops?|jhumkas?|drops?)\\b", Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Bracelets", null, Pattern.compile("\\b(?:bracelets?|cuffs?|bangles?)\\b", Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Chains", null, Pattern.compile("\\bchains?\\b", Pattern.CASE_INSENSITIVE)),
            new SubjectPattern("Pendants", null, Pattern.compile("\\b(?:pendants?|lockets?)\\b", Pattern.CASE_INSENSITIVE))
    );

    private static final Set<String> STOP_WORDS = Set.of(
            "what", "which", "where", "when", "have", "with", "this", "that", "from",
            "your", "about", "much", "does", "cost", "price", "show", "find", "want",
            "need", "some", "best", "good", "nice", "jewelwise", "jewellery", "jewelry",
            "please", "would", "could", "tell", "give", "recommend", "suggest", "compare",
            "better", "difference", "between", "versus", "pros", "cons", "choose", "should",
            "durable", "wear", "daily"
    );

    private record SubjectPattern(String label, String baseMaterial, Pattern pattern) {}

    private record SubjectMatch(int start, int end, String label, String baseMaterial) {}

    private final ProductRepository products;

    public ChatCatalogueService(ProductRepository products) {
        this.products = products;
    }

    public record ExtractedPreferences(
            ChatIntent intent,
            List<String> comparisonSubjects,
            List<String> materialsMentioned,
            String category,
            String material,
            String outfit,
            String type,
            String audience,
            BigDecimal maxBudget,
            BigDecimal minBudget,
            boolean solidGoldRequested,
            boolean affordableRequested,
            boolean luxuryRequested,
            List<String> explicitProductIds,
            List<String> searchTokens,
            String currentLower
    ) {
        public boolean isComparisonIntent() {
            return intent == ChatIntent.MATERIAL_COMPARISON || intent == ChatIntent.GENERAL_COMPARISON;
        }

        public boolean hasActiveScoringCriteria() {
            if (intent != ChatIntent.PRODUCT_DISCOVERY) {
                return false;
            }
            return maxBudget != null || category != null || material != null || outfit != null || type != null;
        }

        public String toSummaryLine() {
            List<String> parts = new ArrayList<>();
            parts.add("Intent=" + intent.name());
            if (!comparisonSubjects.isEmpty()) {
                parts.add("ComparisonSubjects=" + String.join(" vs ", comparisonSubjects));
            }
            if (!materialsMentioned.isEmpty()) {
                parts.add("MaterialsMentioned=" + String.join(", ", materialsMentioned));
            }
            if (category != null) parts.add("Category=" + category);
            if (material != null) parts.add("PrimaryMaterialFilter=" + material);
            if (solidGoldRequested) parts.add("SolidGoldRequested=true");
            if (maxBudget != null) parts.add("MaxBudget=INR " + maxBudget.toPlainString());
            if (minBudget != null) parts.add("MinBudget=INR " + minBudget.toPlainString());
            if (outfit != null) parts.add("Outfit=" + outfit);
            if (type != null) parts.add("Occasion/Type=" + type);
            if (audience != null) parts.add("Audience=" + audience);
            if (!explicitProductIds.isEmpty()) parts.add("ProductIDs=" + String.join(",", explicitProductIds));
            return String.join("; ", parts);
        }
    }

    public record ScoredProduct(
            ProductResponse product,
            Double matchScore,
            String matchTier,
            String tierLabel,
            String rationale,
            String tradeoffNote,
            String materialIntegrityNote,
            boolean solidGold
    ) {}

    public record CatalogueContext(
            ExtractedPreferences preferences,
            List<ScoredProduct> topCandidates,
            Map<String, ScoredProduct> allProductsById,
            Map<String, Object> metadata,
            String promptCatalogueBlock
    ) {}

    public CatalogueContext buildContext(String currentMessage, List<ChatHistoryMessage> history, int maxCandidates) {
        String safeCurrent = currentMessage == null ? "" : currentMessage.trim();
        ExtractedPreferences prefs = extractPreferences(safeCurrent, history);

        List<ProductResponse> allProducts = products.search(null, null, null, null, null, null, null, null, "price_asc");
        Map<String, Object> metadata = products.getCatalogueMetadata();

        Map<String, ScoredProduct> allById = new LinkedHashMap<>();
        List<ScoredProduct> evaluated = new ArrayList<>(allProducts.size());
        for (ProductResponse p : allProducts) {
            ScoredProduct sp = evaluateProduct(prefs, p);
            allById.put(p.id().toUpperCase(Locale.ROOT), sp);
            evaluated.add(sp);
        }

        int effectiveCandidateLimit = switch (prefs.intent()) {
            case MATERIAL_COMPARISON, GENERAL_COMPARISON -> Math.min(8, Math.max(4, maxCandidates));
            case GENERAL_CONVERSATION -> 4;
            case JEWELLERY_KNOWLEDGE, JEWELLERY_CARE, BUYING_ADVICE, JEWELWISE_HELP, GREETING -> 0;
            case PRODUCT_DISCOVERY -> Math.max(4, maxCandidates);
        };

        List<ScoredProduct> selected = selectTopCandidates(prefs, evaluated, allById, effectiveCandidateLimit);
        String promptBlock = buildPromptCatalogueBlock(prefs, selected, metadata);

        return new CatalogueContext(prefs, selected, allById, metadata, promptBlock);
    }

    public ExtractedPreferences extractPreferences(String currentMessage, List<ChatHistoryMessage> history) {
        String safeCurrent = currentMessage == null ? "" : currentMessage.trim();
        String curLower = safeCurrent.toLowerCase(Locale.ROOT);

        List<String> explicitIds = new ArrayList<>();
        collectProductIds(safeCurrent, explicitIds);

        List<SubjectMatch> currentMaterialMatches = extractSubjectMatches(curLower, MATERIAL_SUBJECT_PATTERNS);
        List<String> currentSubjects = currentMaterialMatches.stream().map(SubjectMatch::label).distinct().toList();
        List<String> currentBaseMaterials = currentMaterialMatches.stream()
                .map(SubjectMatch::baseMaterial)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<String> currentCategorySubjects = extractSubjectMatches(curLower, CATEGORY_SUBJECT_PATTERNS)
                .stream().map(SubjectMatch::label).distinct().toList();

        String category = detectCategory(curLower);
        String outfit = detectOutfit(curLower);
        String type = detectType(curLower);
        String audience = detectAudience(curLower);
        BigDecimal maxBudget = extractMaxBudget(curLower);
        BigDecimal minBudget = extractPrice(OVER_PRICE_PATTERN, curLower);
        boolean solidGoldReq = containsAny(curLower, "solid gold", "pure gold", "18k gold", "14k gold", "22k gold", "real gold", "18k solid gold", "22k solid gold");
        boolean affordableReq = containsAny(curLower, "cheap", "affordable", "lowest", "budget-friendly", "inexpensive", "economical");
        boolean luxuryReq = containsAny(curLower, "expensive", "highest", "luxury", "premium", "bridal", "statement");

        if (maxBudget == null && affordableReq) {
            maxBudget = new BigDecimal("2500");
        }

        boolean explicitProductSearch = EXPLICIT_PRODUCT_SEARCH_VERBS.matcher(curLower).find()
                || maxBudget != null || minBudget != null;
        boolean informationalExplanatory = !explicitProductSearch
                && (KNOWLEDGE_QUESTION_PATTERN.matcher(curLower).find()
                || CARE_INTENT_PATTERN.matcher(curLower).find()
                || BUYING_ADVICE_PATTERN.matcher(curLower).find()
                || JEWELWISE_HELP_PATTERN.matcher(curLower).find());

        boolean explicitComparisonSignal = !informationalExplanatory
                && hasComparisonSignal(curLower, currentSubjects, currentCategorySubjects, explicitIds);
        boolean followUpReference = isFollowUpPhrase(curLower);

        List<String> comparisonSubjects = new ArrayList<>();
        List<String> materialsMentioned = new ArrayList<>(currentBaseMaterials);

        if (explicitComparisonSignal) {
            if (currentSubjects.size() >= 2) {
                comparisonSubjects.addAll(currentSubjects);
            } else if (explicitIds.size() >= 2) {
                comparisonSubjects.addAll(explicitIds);
            } else if (currentCategorySubjects.size() >= 2) {
                comparisonSubjects.addAll(currentCategorySubjects);
            } else if (history != null && !history.isEmpty()) {
                // Recover prior subject from conversation history for follow-up comparisons
                List<String> priorSubjects = recoverSubjectsFromHistory(history, currentSubjects, currentCategorySubjects);
                for (String s : priorSubjects) {
                    if (!comparisonSubjects.contains(s)) comparisonSubjects.add(s);
                }
                for (String s : currentSubjects) {
                    if (!comparisonSubjects.contains(s)) comparisonSubjects.add(s);
                }
                if (comparisonSubjects.size() < 2) {
                    for (String c : currentCategorySubjects) {
                        if (!comparisonSubjects.contains(c)) comparisonSubjects.add(c);
                    }
                }
            }
        } else if (followUpReference && history != null && !history.isEmpty()) {
            // Check if the previous turn was a comparison follow-up (e.g. "What about for daily wear?")
            List<String> priorComparisonSubjects = recoverComparisonContextFromHistory(history);
            if (priorComparisonSubjects.size() >= 2 && currentSubjects.isEmpty()) {
                comparisonSubjects.addAll(priorComparisonSubjects);
            }
        }

        // Synchronize ordered base materials from resolved comparison subjects when relevant
        if (!comparisonSubjects.isEmpty()) {
            for (String subj : comparisonSubjects) {
                String base = toBaseMaterial(subj);
                if (base != null && !materialsMentioned.contains(base)) {
                    // Preserve subject order cleanly
                    materialsMentioned = mergeBaseMaterialsInSubjectOrder(comparisonSubjects);
                    break;
                }
            }
            if (materialsMentioned.isEmpty()) {
                materialsMentioned = mergeBaseMaterialsInSubjectOrder(comparisonSubjects);
            }
        }

        ChatIntent intent = classifyIntent(
                curLower,
                explicitComparisonSignal,
                comparisonSubjects,
                currentSubjects,
                currentCategorySubjects,
                explicitIds,
                category,
                outfit,
                type,
                audience,
                maxBudget,
                minBudget,
                solidGoldReq,
                luxuryReq
        );

        // Determine single primary material ONLY when NOT a multi-material comparison
        String primaryMaterial = null;
        if (intent == ChatIntent.PRODUCT_DISCOVERY) {
            primaryMaterial = materialsMentioned.isEmpty() ? null : materialsMentioned.get(0);
        }

        // Carry forward search context from recent user history ONLY for non-comparison product follow-ups
        if (intent == ChatIntent.PRODUCT_DISCOVERY && history != null && !history.isEmpty()) {
            List<ChatHistoryMessage> userTurns = new ArrayList<>();
            for (ChatHistoryMessage h : history) {
                if (h != null && "user".equals(h.normalizedRole())) {
                    userTurns.add(h);
                }
            }
            for (int i = userTurns.size() - 1; i >= 0; i--) {
                String prev = userTurns.get(i).sanitizedContent();
                String prevLower = prev.toLowerCase(Locale.ROOT);
                if (explicitIds.isEmpty()) collectProductIds(prev, explicitIds);
                if (category == null) category = detectCategory(prevLower);
                if (primaryMaterial == null) {
                    List<String> prevMats = extractBaseMaterialsInOrder(prevLower);
                    if (!prevMats.isEmpty()) {
                        primaryMaterial = prevMats.get(0);
                        if (!materialsMentioned.contains(primaryMaterial)) {
                            materialsMentioned.add(primaryMaterial);
                        }
                    }
                }
                if (outfit == null) outfit = detectOutfit(prevLower);
                if (type == null) type = detectType(prevLower);
                if (audience == null) audience = detectAudience(prevLower);
                if (maxBudget == null) maxBudget = extractMaxBudget(prevLower);
                if (minBudget == null) minBudget = extractPrice(OVER_PRICE_PATTERN, prevLower);
                if (!solidGoldReq && containsAny(prevLower, "solid gold", "pure gold", "real gold")) {
                    solidGoldReq = true;
                }
            }
        }

        // Clean single-subject comparison check: if comparison requested for 1 explicit ID + 1 type/keyword
        if (intent == ChatIntent.MATERIAL_COMPARISON && comparisonSubjects.size() < 2 && currentSubjects.size() >= 2) {
            comparisonSubjects = new ArrayList<>(currentSubjects);
        }

        List<String> tokens = Arrays.stream(curLower.replaceAll("[^a-z0-9\\s-]", " ").split("\\s+"))
                .filter(t -> t.length() >= 3 && !STOP_WORDS.contains(t))
                .distinct()
                .limit(8)
                .toList();

        return new ExtractedPreferences(
                intent,
                List.copyOf(comparisonSubjects),
                List.copyOf(materialsMentioned),
                category,
                primaryMaterial,
                outfit,
                type,
                audience,
                maxBudget,
                minBudget,
                solidGoldReq,
                affordableReq,
                luxuryReq,
                List.copyOf(explicitIds),
                tokens,
                curLower
        );
    }

    private boolean hasComparisonSignal(
            String curLower,
            List<String> currentMaterialSubjects,
            List<String> currentCategorySubjects,
            List<String> explicitIds
    ) {
        // Karat comparisons ("18K vs 22K gold") and explanatory "why is X costlier than Y" belong to JEWELLERY_KNOWLEDGE
        if (KARAT_PURITY_PATTERN.matcher(curLower).find() && currentMaterialSubjects.size() <= 1 && explicitIds.isEmpty()) {
            return false;
        }
        if (curLower.startsWith("why ") || containsAny(curLower, "costlier than", "more expensive than", "pricier than", "same as")) {
            return false;
        }
        if (COMPARISON_PHRASE_PATTERN.matcher(curLower).find()) {
            return true;
        }
        if (containsAny(curLower, "tarnish", "tarnishing", "durability", "hypoallergenic")
                && (currentMaterialSubjects.size() >= 2 || containsAny(curLower, "or", "and"))) {
            return true;
        }
        if (currentMaterialSubjects.size() >= 2 && containsAny(curLower, "or", "and", "between", "over")) {
            return true;
        }
        if (currentCategorySubjects.size() >= 2 && containsAny(curLower, "or", "between")) {
            return true;
        }
        return explicitIds.size() >= 2 && containsAny(curLower, "or", "and", "between");
    }

    private boolean isFollowUpPhrase(String curLower) {
        return containsAny(curLower, "that", "them", "these", "those", "both", "what about", "how about", "which one", "instead");
    }

    private ChatIntent classifyIntent(
            String curLower,
            boolean explicitComparisonSignal,
            List<String> comparisonSubjects,
            List<String> currentMaterialSubjects,
            List<String> currentCategorySubjects,
            List<String> explicitIds,
            String category,
            String outfit,
            String type,
            String audience,
            BigDecimal maxBudget,
            BigDecimal minBudget,
            boolean solidGoldReq,
            boolean luxuryReq
    ) {
        // 1. Explicit comparison routes (preserved from Phase 2)
        if (comparisonSubjects.size() >= 2) {
            boolean hasAnyMaterialSubject = comparisonSubjects.stream().anyMatch(s -> toBaseMaterial(s) != null);
            return hasAnyMaterialSubject ? ChatIntent.MATERIAL_COMPARISON : ChatIntent.GENERAL_COMPARISON;
        }
        if (explicitComparisonSignal) {
            if (!currentMaterialSubjects.isEmpty()) {
                return ChatIntent.MATERIAL_COMPARISON;
            }
            if (!currentCategorySubjects.isEmpty() || !explicitIds.isEmpty() || outfit != null || type != null) {
                return ChatIntent.GENERAL_COMPARISON;
            }
            return ChatIntent.GENERAL_COMPARISON;
        }

        // 2. Greetings (short greetings without search/question payload)
        boolean isShortGreeting = curLower.matches("^(hi|hello|hey|namaste|good morning|good evening|good afternoon|help|start)[!.,?\\s]*$")
                && curLower.length() < 34;
        if (isShortGreeting) {
            return ChatIntent.GREETING;
        }

        // 3. Preserved delivery / COD / payment policy queries under GENERAL_CONVERSATION
        boolean isDeliveryOrPaymentPolicy = containsAny(curLower, "delivery", "shipping", "cod", "cash on delivery", "payment", "pay")
                && category == null && maxBudget == null && currentMaterialSubjects.isEmpty();
        if (isDeliveryOrPaymentPolicy) {
            return ChatIntent.GENERAL_CONVERSATION;
        }

        boolean explicitProductSearch = EXPLICIT_PRODUCT_SEARCH_VERBS.matcher(curLower).find()
                || maxBudget != null || minBudget != null;

        // 4. JewelWise Help Centre (platform guidance, scoring weights, filters, comparing, troubleshooting)
        if (!explicitProductSearch && JEWELWISE_HELP_PATTERN.matcher(curLower).find()) {
            return ChatIntent.JEWELWISE_HELP;
        }

        // 5. Jewellery Care (cleaning, storage, polish, tarnish prevention)
        if (!explicitProductSearch && CARE_INTENT_PATTERN.matcher(curLower).find()) {
            return ChatIntent.JEWELLERY_CARE;
        }

        // 6. Buying Advice (budget planning, engagement/wedding buying guides, selection advice)
        if (!explicitProductSearch && BUYING_ADVICE_PATTERN.matcher(curLower).find()) {
            return ChatIntent.BUYING_ADVICE;
        }

        // 7. General Jewellery Knowledge (metals, karats, gemstones, 4Cs, lab-grown, tarnish science, terminology)
        if (!explicitProductSearch && KNOWLEDGE_QUESTION_PATTERN.matcher(curLower).find()) {
            return ChatIntent.JEWELLERY_KNOWLEDGE;
        }

        // 8. General conversational policy / non-catalogue open questions
        boolean isGeneralChatQuestion = containsAny(curLower, "trade-off", "trade-offs", "tradeoff", "scoring", "match score")
                && category == null && maxBudget == null && currentMaterialSubjects.isEmpty();
        if (isGeneralChatQuestion) {
            return ChatIntent.GENERAL_CONVERSATION;
        }

        // 9. Catalogue Product Discovery
        boolean hasDiscoverySignal = !explicitIds.isEmpty()
                || category != null
                || !currentMaterialSubjects.isEmpty()
                || outfit != null
                || type != null
                || audience != null
                || maxBudget != null
                || minBudget != null
                || solidGoldReq
                || luxuryReq
                || PRODUCT_DISCOVERY_VERBS.matcher(curLower).find();

        return hasDiscoverySignal ? ChatIntent.PRODUCT_DISCOVERY : ChatIntent.GENERAL_CONVERSATION;
    }

    private List<String> recoverSubjectsFromHistory(
            List<ChatHistoryMessage> history,
            List<String> excludeMaterials,
            List<String> excludeCategories
    ) {
        List<String> recovered = new ArrayList<>();
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatHistoryMessage h = history.get(i);
            if (h == null || !h.isValidTurn()) continue;
            String textLower = h.sanitizedContent().toLowerCase(Locale.ROOT);
            List<SubjectMatch> matMatches = extractSubjectMatches(textLower, MATERIAL_SUBJECT_PATTERNS);
            for (SubjectMatch sm : matMatches) {
                if (!excludeMaterials.contains(sm.label()) && !recovered.contains(sm.label())) {
                    recovered.add(sm.label());
                }
            }
            if (!recovered.isEmpty()) {
                return recovered;
            }
            if (excludeCategories.size() == 1) {
                List<SubjectMatch> catMatches = extractSubjectMatches(textLower, CATEGORY_SUBJECT_PATTERNS);
                for (SubjectMatch sm : catMatches) {
                    if (!excludeCategories.contains(sm.label()) && !recovered.contains(sm.label())) {
                        recovered.add(sm.label());
                    }
                }
                if (!recovered.isEmpty()) return recovered;
            }
        }
        return recovered;
    }

    private List<String> recoverComparisonContextFromHistory(List<ChatHistoryMessage> history) {
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatHistoryMessage h = history.get(i);
            if (h == null || !"user".equals(h.normalizedRole())) continue;
            String prevLower = h.sanitizedContent().toLowerCase(Locale.ROOT);
            List<SubjectMatch> mats = extractSubjectMatches(prevLower, MATERIAL_SUBJECT_PATTERNS);
            List<String> labels = mats.stream().map(SubjectMatch::label).distinct().toList();
            if (labels.size() >= 2 && hasComparisonSignal(prevLower, labels, List.of(), List.of())) {
                return labels;
            }
        }
        return List.of();
    }

    private List<SubjectMatch> extractSubjectMatches(String lower, List<SubjectPattern> patterns) {
        if (lower == null || lower.isBlank()) return List.of();
        List<SubjectMatch> accepted = new ArrayList<>();
        for (SubjectPattern sp : patterns) {
            Matcher m = sp.pattern().matcher(lower);
            while (m.find()) {
                int s = m.start();
                int e = m.end();
                boolean overlaps = accepted.stream().anyMatch(existing -> s < existing.end() && e > existing.start());
                if (!overlaps) {
                    accepted.add(new SubjectMatch(s, e, sp.label(), sp.baseMaterial()));
                }
            }
        }
        accepted.sort(Comparator.comparingInt(SubjectMatch::start));
        return accepted;
    }

    public List<String> extractBaseMaterialsInOrder(String lower) {
        return extractSubjectMatches(lower, MATERIAL_SUBJECT_PATTERNS).stream()
                .map(SubjectMatch::baseMaterial)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private List<String> mergeBaseMaterialsInSubjectOrder(List<String> subjects) {
        List<String> out = new ArrayList<>();
        for (String subj : subjects) {
            String base = toBaseMaterial(subj);
            if (base != null && !out.contains(base)) {
                out.add(base);
            }
        }
        return List.copyOf(out);
    }

    public String toBaseMaterial(String subject) {
        if (subject == null) return null;
        return switch (subject) {
            case "Solid Gold", "Gold-Plated", "Gold" -> "Gold";
            case "Solid Platinum", "Platinum-Clad / Bonded Silver", "Platinum" -> "Platinum";
            case "Silver" -> "Silver";
            case "Pearl" -> "Pearl";
            case "Diamond/Stones" -> "Diamond/Stones";
            default -> null;
        };
    }

    public ScoredProduct evaluateProduct(ExtractedPreferences prefs, ProductResponse p) {
        boolean solidGold = isSolidGold(p);
        String materialNote = buildMaterialIntegrityNote(p, solidGold);

        if (prefs.isComparisonIntent()) {
            return new ScoredProduct(
                    p, null, "comparison", "Comparison Example",
                    buildCatalogueHighlight(p, materialNote),
                    null, materialNote, solidGold
            );
        }

        if (!prefs.hasActiveScoringCriteria()) {
            return new ScoredProduct(
                    p, null, "catalogue", "Catalogue Item",
                    buildCatalogueHighlight(p, materialNote),
                    null, materialNote, solidGold
            );
        }

        int totalWeight = 0;
        double earned = 0.0;
        List<String> matched = new ArrayList<>();
        List<String> tradeoffs = new ArrayList<>();

        // 1. Budget (30%)
        if (prefs.maxBudget() != null && prefs.maxBudget().compareTo(BigDecimal.ZERO) > 0) {
            totalWeight += WEIGHT_BUDGET;
            BigDecimal maxB = prefs.maxBudget();
            if (p.price().compareTo(maxB) <= 0) {
                earned += WEIGHT_BUDGET;
                matched.add("Within ₹" + formatInr(maxB) + " budget (₹" + formatInr(p.price()) + ")");
            } else {
                BigDecimal overrun = p.price().subtract(maxB);
                double ratio = overrun.divide(maxB, 4, RoundingMode.HALF_UP).doubleValue();
                double sat = Math.max(0.0, 1.0 - ratio);
                earned += WEIGHT_BUDGET * sat;
                int pct = (int) Math.round(ratio * 100.0);
                tradeoffs.add("Exceeds ₹" + formatInr(maxB) + " budget by ₹" + formatInr(overrun) + " (+" + pct + "%)");
            }
        }

        // 2. Category (25%)
        if (prefs.category() != null) {
            totalWeight += WEIGHT_CATEGORY;
            if (prefs.category().equalsIgnoreCase(p.category())) {
                earned += WEIGHT_CATEGORY;
                matched.add("Exact category: " + p.category());
            } else if (isCompatibleCategory(prefs.category(), p.category())) {
                earned += WEIGHT_CATEGORY * 0.5;
                tradeoffs.add("Related category (" + p.category() + " instead of " + prefs.category() + ")");
            } else {
                tradeoffs.add("Category is " + p.category() + " instead of " + prefs.category());
            }
        }

        // 3. Material (20%)
        if (prefs.material() != null) {
            totalWeight += WEIGHT_MATERIAL;
            boolean hasMaterial = p.materials().stream().anyMatch(m -> m.equalsIgnoreCase(prefs.material()));
            if ("Gold".equalsIgnoreCase(prefs.material()) && prefs.solidGoldRequested()) {
                if (solidGold) {
                    earned += WEIGHT_MATERIAL;
                    matched.add("Solid Gold (" + (p.purityKaratage() != null ? p.purityKaratage() : "Solid Gold") + ")");
                } else if (hasMaterial) {
                    earned += WEIGHT_MATERIAL * 0.4;
                    tradeoffs.add("Gold-plated finish (" + safeText(p.purityKaratage(), p.finish()) + "), not solid gold");
                } else {
                    tradeoffs.add("Material is " + String.join(" + ", p.materials()) + " (not solid gold)");
                }
            } else if (hasMaterial) {
                earned += WEIGHT_MATERIAL;
                matched.add("Matches material: " + materialNote);
            } else {
                tradeoffs.add("Material is " + (p.materials().isEmpty() ? safeText(p.finish(), "Other") : String.join(" + ", p.materials()))
                        + " rather than " + prefs.material());
            }
        }

        // 4. Outfit (15%)
        if (prefs.outfit() != null) {
            totalWeight += WEIGHT_OUTFIT;
            boolean hasOutfit = p.outfits().stream().anyMatch(o -> o.equalsIgnoreCase(prefs.outfit()));
            if (hasOutfit) {
                earned += WEIGHT_OUTFIT;
                matched.add("Pairs with " + prefs.outfit());
            } else {
                tradeoffs.add("Styled mainly for " + (p.outfits().isEmpty() ? "versatile looks" : String.join(", ", p.outfits())));
            }
        }

        // 5. Type (10%)
        if (prefs.type() != null) {
            totalWeight += WEIGHT_TYPE;
            double typeSat = calculateTypeSatisfaction(prefs.type(), p.types());
            earned += WEIGHT_TYPE * typeSat;
            if (typeSat >= 1.0) {
                matched.add("Suits " + prefs.type());
            } else if (typeSat > 0.0) {
                tradeoffs.add("Partially suits " + prefs.type() + " (tagged " + String.join(", ", p.types()) + ")");
            } else {
                tradeoffs.add("Tagged for " + (p.types().isEmpty() ? "general wear" : String.join(", ", p.types())));
            }
        }

        double score = totalWeight > 0 ? Math.round((earned / totalWeight) * 1000.0) / 10.0 : 0.0;
        String tier;
        String tierLabel;
        if (tradeoffs.isEmpty() && score >= 100.0) {
            tier = "exact";
            tierLabel = "Exact Match";
        } else if (score >= 70.0) {
            tier = "close";
            tierLabel = "Close Match";
        } else {
            tier = "alternative";
            tierLabel = "Alternative";
        }

        String rationale = !matched.isEmpty()
                ? String.join("; ", matched) + (tradeoffs.isEmpty() ? "." : " — Note: " + tradeoffs.get(0) + ".")
                : (!tradeoffs.isEmpty() ? "Alternative: " + tradeoffs.get(0) + "." : buildCatalogueHighlight(p, materialNote));

        String tradeoffNote = tradeoffs.isEmpty() ? null : String.join("; ", tradeoffs);

        return new ScoredProduct(p, score, tier, tierLabel, rationale, tradeoffNote, materialNote, solidGold);
    }

    private List<ScoredProduct> selectTopCandidates(
            ExtractedPreferences prefs,
            List<ScoredProduct> evaluated,
            Map<String, ScoredProduct> allById,
            int maxCandidates
    ) {
        if (maxCandidates <= 0) {
            return List.of();
        }
        LinkedHashMap<String, ScoredProduct> ordered = new LinkedHashMap<>();

        // Always prioritize explicitly referenced product IDs
        for (String pid : prefs.explicitProductIds()) {
            ScoredProduct sp = allById.get(pid.toUpperCase(Locale.ROOT));
            if (sp != null) {
                ordered.put(sp.product().id(), sp);
            }
        }

        if (prefs.intent() == ChatIntent.MATERIAL_COMPARISON && !prefs.comparisonSubjects().isEmpty()) {
            int numSubjects = prefs.comparisonSubjects().size();
            int perSubjectQuota = Math.max(2, maxCandidates / Math.max(1, numSubjects));
            for (String subject : prefs.comparisonSubjects()) {
                List<ScoredProduct> subjectPool = selectSubjectRepresentatives(evaluated, subject, prefs, perSubjectQuota);
                for (ScoredProduct sp : subjectPool) {
                    if (ordered.size() >= maxCandidates) break;
                    ordered.putIfAbsent(sp.product().id(), sp);
                }
            }
            if (ordered.size() < maxCandidates) {
                for (ScoredProduct sp : evaluated) {
                    if (ordered.size() >= maxCandidates) break;
                    boolean matchesAny = prefs.comparisonSubjects().stream().anyMatch(subj -> matchesSubject(sp.product(), subj));
                    if (matchesAny) ordered.putIfAbsent(sp.product().id(), sp);
                }
            }
            return new ArrayList<>(ordered.values());
        }

        Comparator<ScoredProduct> comparator = (a, b) -> {
            int kwA = keywordRelevance(a.product(), prefs.searchTokens());
            int kwB = keywordRelevance(b.product(), prefs.searchTokens());

            if (prefs.hasActiveScoringCriteria()) {
                double sa = a.matchScore() == null ? 0.0 : a.matchScore();
                double sb = b.matchScore() == null ? 0.0 : b.matchScore();
                if (Double.compare(sb, sa) != 0) return Double.compare(sb, sa);
            }
            if (kwB != kwA) return Integer.compare(kwB, kwA);
            if (prefs.audience() != null) {
                boolean audA = matchesAudience(a.product().audience(), prefs.audience());
                boolean audB = matchesAudience(b.product().audience(), prefs.audience());
                if (audA != audB) return audA ? -1 : 1;
            }
            if (prefs.minBudget() != null) {
                boolean minA = a.product().price().compareTo(prefs.minBudget()) >= 0;
                boolean minB = b.product().price().compareTo(prefs.minBudget()) >= 0;
                if (minA != minB) return minA ? -1 : 1;
            }
            if (prefs.luxuryRequested()) {
                int priceCmp = b.product().price().compareTo(a.product().price());
                if (priceCmp != 0) return priceCmp;
            }
            int priceCmp = a.product().price().compareTo(b.product().price());
            return priceCmp != 0 ? priceCmp : a.product().name().compareToIgnoreCase(b.product().name());
        };

        List<ScoredProduct> sorted = new ArrayList<>(evaluated);
        sorted.sort(comparator);

        if (prefs.hasActiveScoringCriteria() || !prefs.searchTokens().isEmpty()) {
            for (ScoredProduct sp : sorted) {
                if (ordered.size() >= maxCandidates) break;
                ordered.putIfAbsent(sp.product().id(), sp);
            }
        } else {
            // Balanced cross-category slice for open-ended queries
            Set<String> seenCats = new HashSet<>();
            for (ScoredProduct sp : sorted) {
                if (ordered.size() >= maxCandidates) break;
                if (seenCats.add(sp.product().category())) {
                    ordered.putIfAbsent(sp.product().id(), sp);
                }
            }
            for (ScoredProduct sp : sorted) {
                if (ordered.size() >= maxCandidates) break;
                ordered.putIfAbsent(sp.product().id(), sp);
            }
        }

        return new ArrayList<>(ordered.values());
    }

    public List<ScoredProduct> selectSubjectRepresentatives(
            List<ScoredProduct> allEvaluated,
            String subject,
            ExtractedPreferences prefs,
            int limit
    ) {
        List<ScoredProduct> matches = new ArrayList<>();
        for (ScoredProduct sp : allEvaluated) {
            if (matchesSubject(sp.product(), subject)) {
                matches.add(sp);
            }
        }
        matches.sort((a, b) -> {
            boolean catA = prefs.category() != null && prefs.category().equalsIgnoreCase(a.product().category());
            boolean catB = prefs.category() != null && prefs.category().equalsIgnoreCase(b.product().category());
            if (catA != catB) return catA ? -1 : 1;

            boolean typeA = prefs.type() != null && a.product().types().stream().anyMatch(t -> t.equalsIgnoreCase(prefs.type()));
            boolean typeB = prefs.type() != null && b.product().types().stream().anyMatch(t -> t.equalsIgnoreCase(prefs.type()));
            if (typeA != typeB) return typeA ? -1 : 1;

            return a.product().price().compareTo(b.product().price());
        });

        List<ScoredProduct> selected = new ArrayList<>();
        // For Platinum, prioritize showing both a clad/bonded item AND a solid 950 platinum item cleanly
        if ("Platinum".equals(subject) && matches.size() >= 2 && limit >= 2) {
            matches.stream().filter(sp -> isSolidPlatinum(sp.product())).findFirst().ifPresent(selected::add);
            matches.stream().filter(sp -> !isSolidPlatinum(sp.product())).findFirst().ifPresent(sp -> {
                if (!selected.contains(sp)) selected.add(sp);
            });
        }
        Set<String> seenCategories = new HashSet<>();
        for (ScoredProduct sp : selected) seenCategories.add(sp.product().category());
        for (ScoredProduct sp : matches) {
            if (selected.size() >= limit) break;
            if (!selected.contains(sp) && seenCategories.add(sp.product().category())) {
                selected.add(sp);
            }
        }
        for (ScoredProduct sp : matches) {
            if (selected.size() >= limit) break;
            if (!selected.contains(sp)) {
                selected.add(sp);
            }
        }
        return selected;
    }

    public boolean matchesSubject(ProductResponse p, String subject) {
        if (p == null || subject == null) return false;
        return switch (subject) {
            case "Solid Gold" -> isSolidGold(p);
            case "Gold-Plated" -> p.isGold() && !isSolidGold(p);
            case "Solid Platinum" -> hasBaseMaterial(p, "Platinum") && isSolidPlatinum(p);
            case "Platinum-Clad / Bonded Silver" -> hasBaseMaterial(p, "Platinum") && !isSolidPlatinum(p);
            case "Platinum" -> hasBaseMaterial(p, "Platinum");
            case "Silver" -> hasBaseMaterial(p, "Silver");
            case "Gold" -> hasBaseMaterial(p, "Gold");
            case "Pearl" -> hasBaseMaterial(p, "Pearl");
            case "Diamond/Stones" -> hasBaseMaterial(p, "Diamond/Stones");
            default -> p.category().equalsIgnoreCase(subject) || p.id().equalsIgnoreCase(subject);
        };
    }

    private boolean hasBaseMaterial(ProductResponse p, String material) {
        return p.materials() != null && p.materials().stream().anyMatch(m -> m.equalsIgnoreCase(material));
    }

    private String buildPromptCatalogueBlock(
            ExtractedPreferences prefs,
            List<ScoredProduct> candidates,
            Map<String, Object> metadata
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("CATALOGUE SUMMARY:\n");
        sb.append("- Live products: ").append(metadata.getOrDefault("totalProducts", 70))
                .append(" across 7 categories (Rings, Bands, Necklaces, Earrings, Bracelets, Chains, Pendants; 10 each).\n");
        sb.append("- Price range: ₹").append(metadata.getOrDefault("minPrice", 499))
                .append(" to ₹").append(metadata.getOrDefault("maxPrice", 40361)).append(" INR.\n");
        sb.append("- Delivery: Free insured delivery >= ₹2,000 (₹99 below ₹2,000).\n");
        sb.append("- Scoring weights: Budget (30%), Category (25%), Material (20%), Outfit (15%), Type (10%).\n");
        sb.append("- Analysis context: ").append(prefs.toSummaryLine()).append("\n\n");

        if (prefs.intent() == ChatIntent.JEWELWISE_HELP) {
            sb.append("VERIFIED JEWELWISE APPLICATION CAPABILITIES (ONLY describe features below; never invent unimplemented ones):\n");
            sb.append("- Pages: index.html (Home), shop.html (70-piece Catalogue + Filters), recommend.html (Find Jewellery Preference Finder), about.html (About), cart.html (Cart), checkout.html (Simulated Checkout), success.html (Order Confirmation).\n");
            sb.append("- Shop Filters (shop.html): keyword/ID search (#shopSearchInput), Material dropdown, Max Budget dropdown (Under INR 1,500 to 50,000), Sort By (Featured, Price Asc/Desc, Name A-Z), Shop For audience pills (All/Women/Men/Unisex), Category tabs, Reset All Filters.\n");
            sb.append("- Preference Finder (recommend.html): 5 optional fields — Maximum Budget in INR (30%), Category (25%, 50% compatible credit for Rings<->Bands and Necklaces<->Chains<->Pendants), Material (20%), Outfit (15%), Usage Type (10%).\n");
            sb.append("- Recommendation Tiers & Troubleshooting: Exact Match (100%), Close Match (70-99%), Alternative (<70% always visible with Satisfied/Partial/Unsatisfied breakdowns). Reset to Any clears fields; offline fallback uses built-in sample data if /api/products is unreachable. AI Outfit Matcher previews uploaded outfit images in-browser.\n");
            sb.append("- Chatbot Fallback & Retry: If Gemini is unconfigured, rate-limited, or times out (28s backend / 35s client), Catalogue Mode answers knowledge, comparisons, Help Centre, and catalogue queries deterministically.\n\n");
        }

        if (candidates.isEmpty()) {
            sb.append("NO CATALOGUE CARDS REQUIRED: Answer directly and thoroughly using verified jewellery knowledge or JewelWise Help Centre facts, and keep selectedProductIds as [].\n");
        } else if (prefs.intent() == ChatIntent.GENERAL_CONVERSATION && candidates.size() <= 4) {
            sb.append("SAMPLE CATALOGUE ITEMS (Only reference if relevant; do not force product cards):\n");
        } else {
            sb.append("GROUNDED CATALOGUE CANDIDATES (ONLY use IDs/prices/specs from this list):\n");
        }

        for (ScoredProduct sp : candidates) {
            ProductResponse p = sp.product();
            sb.append("- [").append(p.id()).append("] ").append(p.name())
                    .append(" | Cat=").append(p.category())
                    .append(" | Aud=").append(p.audience())
                    .append(" | ₹").append(formatInr(p.price()))
                    .append(" | Spec=").append(sp.materialIntegrityNote())
                    .append(" | Finish=").append(safeText(p.finish(), "Classic"));
            if (p.illustrativeSpecification()) {
                sb.append(" [Illustrative Spec]");
            }
            if (prefs.intent() != ChatIntent.GENERAL_CONVERSATION) {
                sb.append(" | Outfits=").append(p.outfits().isEmpty() ? "Any" : String.join(",", p.outfits()))
                        .append(" | Types=").append(p.types().isEmpty() ? "Daily" : String.join(",", p.types()));
                if (sp.matchScore() != null) {
                    sb.append(" | Match=").append(sp.matchScore()).append("% (").append(sp.tierLabel()).append(")");
                }
                if (sp.tradeoffNote() != null) {
                    sb.append(" | Tradeoff=").append(sp.tradeoffNote());
                }
                sb.append(" | Desc=").append(truncate(p.description(), 90));
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    public boolean isSolidGold(ProductResponse p) {
        if (p == null || !p.isGold()) return false;
        String text = (safeText(p.purityKaratage(), "") + " " + safeText(p.finish(), "")).trim();
        return !PLATED_TERMS_PATTERN.matcher(text).find()
                && !text.toLowerCase(Locale.ROOT).contains("not solid gold")
                && !text.toLowerCase(Locale.ROOT).contains("non-gold");
    }

    public boolean isSolidPlatinum(ProductResponse p) {
        if (p == null || !hasBaseMaterial(p, "Platinum")) return false;
        String text = (safeText(p.purityKaratage(), "") + " " + safeText(p.finish(), "") + " " + safeText(p.name(), "")).toLowerCase(Locale.ROOT);
        if (text.contains("clad") || text.contains("bonded") || text.contains("sleeved")
                || text.contains("silver core") || text.contains("platinum-finish")
                || text.contains("platinum finish") || text.contains("platinum-look")) {
            return false;
        }
        return text.contains("solid platinum") || (text.contains("950") && text.contains("pure platinum"));
    }

    public String buildMaterialIntegrityNote(ProductResponse p, boolean solidGold) {
        String mats = p.materials().isEmpty() ? safeText(p.finish(), "Jewellery alloy") : String.join(" + ", p.materials());
        String purity = safeText(p.purityKaratage(), "");
        if (solidGold) {
            return purity.isEmpty() ? "Solid Gold (" + mats + ")" : purity;
        }
        if (p.isGold()) {
            return purity.isEmpty()
                    ? "Gold-plated finish (" + safeText(p.finish(), "Brass/Alloy") + ", Not Solid Gold)"
                    : purity + (purity.toLowerCase(Locale.ROOT).contains("not solid gold") ? "" : " (Not Solid Gold)");
        }
        if (hasBaseMaterial(p, "Platinum")) {
            if (isSolidPlatinum(p)) {
                return purity.isEmpty() ? "950 Solid Platinum" : purity;
            }
            String lowerPurity = purity.toLowerCase(Locale.ROOT);
            String qualifier = lowerPurity.contains("clad") ? "Platinum-Clad over 925 Silver (Not solid platinum)"
                    : (lowerPurity.contains("bonded") ? "Platinum-Bonded 925 Silver (Not solid platinum)"
                    : (lowerPurity.contains("sleeved") ? "Platinum-Sleeved Comfort Core (Not full solid platinum)"
                    : "Platinum-Finish Construction (Not solid platinum)"));
            return purity.isEmpty() ? qualifier : purity + " — " + qualifier;
        }
        return purity.isEmpty() ? mats : mats + " — " + purity;
    }

    private String buildCatalogueHighlight(ProductResponse p, String materialNote) {
        return p.category() + " for " + p.audience() + " • " + materialNote + " • Priced at ₹" + formatInr(p.price());
    }

    private boolean isCompatibleCategory(String target, String candidate) {
        String a = target.toLowerCase(Locale.ROOT);
        String b = candidate.toLowerCase(Locale.ROOT);
        if ((a.equals("rings") && b.equals("bands")) || (a.equals("bands") && b.equals("rings"))) return true;
        Set<String> neckwear = Set.of("necklaces", "chains", "pendants");
        return neckwear.contains(a) && neckwear.contains(b);
    }

    private double calculateTypeSatisfaction(String targetType, List<String> productTypes) {
        if (productTypes == null || productTypes.isEmpty()) return 0.0;
        for (String t : productTypes) {
            if (t.equalsIgnoreCase(targetType)) return 1.0;
        }
        Set<String> lowerTypes = new HashSet<>();
        for (String t : productTypes) lowerTypes.add(t.toLowerCase(Locale.ROOT));

        if (targetType.equalsIgnoreCase("Professional/Work") && lowerTypes.contains("daily wear")) return 0.7;
        if (targetType.equalsIgnoreCase("Daily Wear") && lowerTypes.contains("professional/work")) return 0.6;
        if (targetType.equalsIgnoreCase("Partywear") &&
                (lowerTypes.contains("professional/work") || lowerTypes.contains("traditional/festive"))) return 0.4;
        if (targetType.equalsIgnoreCase("Traditional/Festive") && lowerTypes.contains("partywear")) return 0.4;
        return 0.0;
    }

    private int keywordRelevance(ProductResponse p, List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) return 0;
        String hay = (safeText(p.id(), "") + " " + safeText(p.name(), "") + " " + safeText(p.category(), "")
                + " " + safeText(p.finish(), "") + " " + safeText(p.description(), "")
                + " " + safeText(p.designDetails(), "") + " " + safeText(p.styleCharacteristics(), "")
                + " " + String.join(" ", p.materials())).toLowerCase(Locale.ROOT);
        int hits = 0;
        for (String tok : tokens) {
            if (hay.contains(tok)) {
                hits += p.name().toLowerCase(Locale.ROOT).contains(tok) ? 3 : 1;
            }
        }
        return hits;
    }

    private boolean matchesAudience(String productAudience, String requestedAudience) {
        if (requestedAudience == null) return true;
        if (productAudience == null) return false;
        if (productAudience.equalsIgnoreCase(requestedAudience)) return true;
        return productAudience.equalsIgnoreCase("Unisex")
                && (requestedAudience.equalsIgnoreCase("Men") || requestedAudience.equalsIgnoreCase("Women"));
    }

    private void collectProductIds(String text, List<String> target) {
        if (text == null || text.isBlank()) return;
        Matcher m = PRODUCT_ID_PATTERN.matcher(text);
        while (m.find()) {
            String id = m.group(0).toUpperCase(Locale.ROOT);
            if (!target.contains(id)) target.add(id);
        }
    }

    public String detectCategory(String lower) {
        if (containsAny(lower, "ring", "rings")) return "Rings";
        if (containsAny(lower, "band", "bands")) return "Bands";
        if (containsAny(lower, "necklace", "necklaces", "choker", "chokers")) return "Necklaces";
        if (containsAny(lower, "earring", "earrings", "stud", "studs", "hoop", "hoops", "jhumka", "jhumkas", "drop", "drops")) return "Earrings";
        if (containsAny(lower, "bracelet", "bracelets", "cuff", "cuffs", "bangle", "bangles")) return "Bracelets";
        if (containsAny(lower, "chain", "chains")) return "Chains";
        if (containsAny(lower, "pendant", "pendants", "locket", "lockets")) return "Pendants";
        return null;
    }

    public String detectMaterial(String lower) {
        List<String> mats = extractBaseMaterialsInOrder(lower);
        return mats.isEmpty() ? null : mats.get(0);
    }

    public String detectOutfit(String lower) {
        if (containsAny(lower, "ethnic", "saree", "kurta", "lehenga", "traditional", "festive")) return "Ethnic Wear";
        if (containsAny(lower, "western", "gown", "cocktail", "party wear", "dress")) return "Party Wear (Western)";
        if (containsAny(lower, "casual", "jeans", "t-shirt")) return "Casual (Jeans & Top)";
        return null;
    }

    public String detectType(String lower) {
        if (containsAny(lower, "office", "work", "professional", "formal", "corporate")) return "Professional/Work";
        if (containsAny(lower, "festive", "wedding", "traditional", "puja", "diwali", "bridal")) return "Traditional/Festive";
        if (containsAny(lower, "party", "partywear", "evening", "date")) return "Partywear";
        if (containsAny(lower, "daily", "everyday", "regular")) return "Daily Wear";
        return null;
    }

    public String detectAudience(String lower) {
        if (containsAny(lower, "women", "woman", "ladies", "her", "girl", "wife", "mother", "mom", "sister", "girlfriend")) return "Women";
        if (containsAny(lower, "men", "man", "mens", "him", "boy", "husband", "brother", "boyfriend")) return "Men";
        if (containsAny(lower, "unisex")) return "Unisex";
        return null;
    }

    private BigDecimal extractMaxBudget(String lower) {
        BigDecimal explicitUnder = extractPrice(UNDER_PRICE_PATTERN, lower);
        if (explicitUnder != null) return explicitUnder;
        if (containsAny(lower, "budget", "under", "max", "within")) {
            return extractPrice(RUPEE_NUMBER_PATTERN, lower);
        }
        return null;
    }

    private BigDecimal extractPrice(Pattern pattern, String lower) {
        Matcher m = pattern.matcher(lower);
        if (!m.find()) return null;
        try {
            long val = Long.parseLong(m.group(1).replace(",", ""));
            String fullMatch = m.group(0).toLowerCase(Locale.ROOT);
            if (fullMatch.endsWith("k") || (m.groupCount() >= 2 && m.group(2) != null)) {
                val = val * 1000L;
            }
            return BigDecimal.valueOf(val);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public boolean containsAny(String text, String... phrases) {
        if (text == null || text.isBlank()) return false;
        for (String p : phrases) {
            if (Pattern.compile("\\b" + Pattern.quote(p) + "\\b").matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    public String formatInr(BigDecimal amount) {
        if (amount == null) return "0";
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.of("en", "IN"));
        nf.setMaximumFractionDigits(0);
        return nf.format(amount);
    }

    private static String safeText(String val, String fallback) {
        return (val == null || val.isBlank()) ? fallback : val.trim();
    }

    private static String truncate(String val, int max) {
        if (val == null) return "";
        String t = val.trim();
        return t.length() <= max ? t : t.substring(0, max - 3) + "...";
    }
}
