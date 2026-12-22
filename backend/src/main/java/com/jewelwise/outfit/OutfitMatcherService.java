package com.jewelwise.outfit;

import com.jewelwise.chat.ChatCatalogueService;
import com.jewelwise.chat.GeminiService;
import com.jewelwise.outfit.OutfitAnalysisResponse.AppliedPreferencesDto;
import com.jewelwise.outfit.OutfitAnalysisResponse.OutfitRecognitionDto;
import com.jewelwise.outfit.OutfitAnalysisResponse.OutfitRecommendedItem;
import com.jewelwise.outfit.OutfitAnalysisResponse.TradeoffComparison;
import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.*;

@Service
public class OutfitMatcherService {

    private static final int MAX_RECOMMENDATIONS = 6;
    private static final double MIN_RELEVANCE_SCORE = 35.0;

    private final OutfitImageValidator imageValidator;
    private final GeminiService geminiService;
    private final ProductRepository productRepository;
    private final ChatCatalogueService catalogueService;

    public OutfitMatcherService(
            OutfitImageValidator imageValidator,
            GeminiService geminiService,
            ProductRepository productRepository,
            ChatCatalogueService catalogueService
    ) {
        this.imageValidator = imageValidator;
        this.geminiService = geminiService;
        this.productRepository = productRepository;
        this.catalogueService = catalogueService;
    }

    public OutfitAnalysisResponse analyzeOutfit(MultipartFile imageFile, OutfitPreferenceHint rawHints) {
        OutfitImageValidator.ValidatedImage validated = imageValidator.validate(imageFile);
        OutfitPreferenceHint hints = normalizeHints(rawHints);

        String budgetLabel = hints.budget() != null
                ? "₹" + catalogueService.formatInr(hints.budget()) + " INR"
                : null;

        GeminiService.OutfitGeminiResult geminiResult = geminiService.analyzeOutfitImage(
                validated.bytes(),
                validated.detectedMimeType(),
                budgetLabel,
                hints.preferredCategory(),
                hints.preferredMaterial(),
                hints.preferredOccasion()
        );

        if (!geminiResult.isSuccess()) {
            throw mapGeminiFailure(geminiResult);
        }

        GeminiService.StructuredOutfitRecognition rec = geminiResult.recognition();
        OutfitRecognitionDto recognitionDto = new OutfitRecognitionDto(
                rec.outfitType(),
                rec.dominantColors(),
                rec.secondaryColors(),
                rec.overallAesthetic(),
                rec.style(),
                rec.pattern(),
                rec.visibleEmbellishments(),
                rec.formality(),
                rec.suggestedOccasion(),
                rec.recommendedJewelleryStyles(),
                rec.recommendedMetalTones(),
                rec.suitableFinishes(),
                rec.suggestedGemstoneColors(),
                rec.stylingSuggestions(),
                rec.confidence(),
                rec.uncertaintyNote()
        );

        List<ProductResponse> allActiveProducts = loadActiveProducts();
        List<ProductResponse> inStockProducts = allActiveProducts.stream()
                .filter(p -> p != null && p.available() && p.stockQuantity() > 0)
                .toList();

        List<ProductResponse> constrainedPool = applyHardUserConstraints(inStockProducts, hints);

        String inferredOutfit = inferJewelWiseOutfit(rec);
        String inferredType = inferJewelWiseType(rec, hints.preferredOccasion());

        List<RankedCandidate> scoredCandidates = new ArrayList<>();
        for (ProductResponse p : constrainedPool) {
            RankedCandidate candidate = scoreProductForOutfit(p, rec, inferredOutfit, inferredType, hints);
            if (candidate != null && candidate.score() >= MIN_RELEVANCE_SCORE) {
                scoredCandidates.add(candidate);
            }
        }

        scoredCandidates.sort(
                Comparator.comparingDouble(RankedCandidate::score).reversed()
                        .thenComparing(c -> c.product().price())
                        .thenComparing(c -> c.product().name())
        );

        List<RankedCandidate> selected = diversifySelection(scoredCandidates, hints.preferredCategory());
        List<OutfitRecommendedItem> recommendations = selected.stream()
                .map(RankedCandidate::toItem)
                .toList();

        boolean matchesFound = !recommendations.isEmpty();
        String noMatchMessage = matchesFound
                ? null
                : buildNoMatchMessage(inStockProducts.size(), constrainedPool.size(), hints, rec);

        List<TradeoffComparison> tradeoffs = buildTradeoffComparisons(rec, constrainedPool, selected);

        return new OutfitAnalysisResponse(
                true,
                geminiResult.modelUsed(),
                recognitionDto,
                recommendations,
                tradeoffs,
                matchesFound,
                noMatchMessage,
                allActiveProducts.size(),
                inStockProducts.size(),
                new AppliedPreferencesDto(
                        hints.budget(),
                        hints.preferredCategory(),
                        hints.preferredMaterial(),
                        hints.preferredOccasion()
                )
        );
    }

    private OutfitMatcherException mapGeminiFailure(GeminiService.OutfitGeminiResult result) {
        return switch (result.status()) {
            case NOT_CONFIGURED -> new OutfitMatcherException(
                    HttpStatus.SERVICE_UNAVAILABLE, "AI_NOT_CONFIGURED", result.userSafeNotice(), true);
            case AUTH_ERROR -> new OutfitMatcherException(
                    HttpStatus.BAD_GATEWAY, "AI_AUTH_ERROR", result.userSafeNotice(), true);
            case RATE_LIMITED -> new OutfitMatcherException(
                    HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMITED", result.userSafeNotice(), true);
            case TIMEOUT -> new OutfitMatcherException(
                    HttpStatus.GATEWAY_TIMEOUT, "AI_TIMEOUT", result.userSafeNotice(), true);
            case MALFORMED_RESPONSE -> new OutfitMatcherException(
                    HttpStatus.BAD_GATEWAY, "AI_INVALID_RESPONSE", result.userSafeNotice(), true);
            case API_ERROR, SERVICE_UNAVAILABLE, SUCCESS -> new OutfitMatcherException(
                    HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE", result.userSafeNotice(), true);
        };
    }

    private OutfitPreferenceHint normalizeHints(OutfitPreferenceHint raw) {
        if (raw == null) return OutfitPreferenceHint.empty();

        BigDecimal budget = raw.budget();
        if (budget != null && budget.compareTo(BigDecimal.ZERO) <= 0) {
            throw new OutfitMatcherException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_BUDGET",
                    "Optional maximum budget must be a positive INR amount.",
                    false
            );
        }

        String category = normalizeCategory(raw.preferredCategory());
        String material = normalizeMaterial(raw.preferredMaterial());
        String occasion = normalizeOccasion(raw.preferredOccasion());

        return new OutfitPreferenceHint(budget, category, material, occasion);
    }

    private String normalizeCategory(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("any") || raw.equalsIgnoreCase("all")) {
            return null;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "ring", "rings" -> "Rings";
            case "band", "bands" -> "Bands";
            case "necklace", "necklaces" -> "Necklaces";
            case "earring", "earrings" -> "Earrings";
            case "bracelet", "bracelets" -> "Bracelets";
            case "chain", "chains" -> "Chains";
            case "pendant", "pendants" -> "Pendants";
            default -> raw.trim();
        };
    }

    private String normalizeMaterial(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("any") || raw.equalsIgnoreCase("all")) {
            return null;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "gold" -> "Gold";
            case "silver" -> "Silver";
            case "platinum" -> "Platinum";
            case "pearl" -> "Pearl";
            case "diamond-stones", "diamond/stones", "diamond", "stones" -> "Diamond/Stones";
            default -> raw.trim();
        };
    }

    private String normalizeOccasion(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("any") || raw.equalsIgnoreCase("all")) {
            return null;
        }
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "daily", "daily wear" -> "Daily Wear";
            case "work", "professional/work", "professional / work" -> "Professional/Work";
            case "traditional-festive", "traditional/festive", "traditional / festive" -> "Traditional/Festive";
            case "partywear", "party wear" -> "Partywear";
            default -> trimmed.length() <= 80 ? trimmed : trimmed.substring(0, 80).trim();
        };
    }

    private List<ProductResponse> loadActiveProducts() {
        List<ProductResponse> list = productRepository.search(null, null, null, null, null, null, null, null, null);
        return list == null ? List.of() : list;
    }

    private List<ProductResponse> applyHardUserConstraints(List<ProductResponse> inStock, OutfitPreferenceHint hints) {
        List<ProductResponse> filtered = new ArrayList<>();
        for (ProductResponse p : inStock) {
            if (hints.budget() != null && (p.price() == null || p.price().compareTo(hints.budget()) > 0)) {
                continue;
            }
            if (hints.preferredCategory() != null && !hints.preferredCategory().equalsIgnoreCase(p.category())) {
                continue;
            }
            if (hints.preferredMaterial() != null && !catalogueService.hasBaseMaterial(p, hints.preferredMaterial())) {
                continue;
            }
            filtered.add(p);
        }
        return filtered;
    }

    private RankedCandidate scoreProductForOutfit(
            ProductResponse p,
            GeminiService.StructuredOutfitRecognition rec,
            String inferredOutfit,
            String inferredType,
            OutfitPreferenceHint hints
    ) {
        boolean solidGold = catalogueService.isSolidGold(p);
        String materialIntegrity = catalogueService.buildMaterialIntegrityNote(p, solidGold);
        String visualPresence = classifyVisualPresence(p);

        String metalText = (safe(p.finish()) + " " + safe(p.colour()) + " " + safe(p.purityKaratage()) + " "
                + String.join(" ", p.materials())).toLowerCase(Locale.ROOT);
        String styleText = (safe(p.styleCharacteristics()) + " " + safe(p.designDetails()) + " "
                + safe(p.description()) + " " + safe(p.name())).toLowerCase(Locale.ROOT);

        double score = 0.0;
        List<String> matchedFactors = new ArrayList<>();

        // 1. Metal Tone & Finish Compatibility (up to 32 pts)
        double metalScore = scoreMetalCompatibility(p, rec, metalText, matchedFactors);
        score += metalScore;

        // 2. Colour & Gemstone Coordination (up to 24 pts)
        double colorScore = scoreColorAndGemstoneHarmony(p, rec, metalText + " " + styleText, matchedFactors);
        score += colorScore;

        // 3. Style Aesthetic & Minimal vs Statement Balance (up to 24 pts)
        double styleScore = scoreStyleAndPresence(rec, visualPresence, styleText, matchedFactors);
        score += styleScore;

        // 4. Outfit & Occasion Alignment (up to 20 pts)
        double occasionScore = scoreOutfitAndOccasion(p, inferredOutfit, inferredType, hints, matchedFactors);
        score += occasionScore;

        double roundedScore = Math.min(99.5, Math.round(score * 10.0) / 10.0);
        if (roundedScore < MIN_RELEVANCE_SCORE) {
            return null;
        }

        // Reuse ChatCatalogueService evaluation for consistent budget/category/material/outfit trade-off note
        ChatCatalogueService.ExtractedPreferences prefsForEval = new ChatCatalogueService.ExtractedPreferences(
                ChatCatalogueService.ChatIntent.PRODUCT_DISCOVERY,
                List.of(),
                hints.preferredMaterial() != null ? List.of(hints.preferredMaterial()) : List.of(),
                hints.preferredCategory(),
                hints.preferredMaterial(),
                inferredOutfit,
                inferredType,
                null,
                hints.budget(),
                null,
                false,
                false,
                false,
                List.of(),
                null,
                List.of(),
                List.of(),
                ""
        );
        ChatCatalogueService.ScoredProduct catEval = catalogueService.evaluateProduct(prefsForEval, p);

        String matchTier = roundedScore >= 78.0
                ? "Strong Outfit Match"
                : (roundedScore >= 58.0 ? "Complementary Match" : "Alternative Styling Option");

        String explanation = buildGroundedExplanation(p, rec, visualPresence, materialIntegrity, hints);
        String tradeoffNote = combineTradeoffNote(catEval.tradeoffNote(), p, materialIntegrity, visualPresence);

        return new RankedCandidate(
                p,
                roundedScore,
                matchTier,
                visualPresence,
                explanation,
                List.copyOf(matchedFactors),
                tradeoffNote,
                materialIntegrity
        );
    }

    private double scoreMetalCompatibility(
            ProductResponse p,
            GeminiService.StructuredOutfitRecognition rec,
            String metalText,
            List<String> matchedFactors
    ) {
        List<String> tones = rec.recommendedMetalTones();
        List<String> finishes = rec.suitableFinishes();
        boolean matchedTone = false;
        double pts = 8.0;

        String tonesCombined = String.join(" ", tones).toLowerCase(Locale.ROOT)
                + " " + String.join(" ", finishes).toLowerCase(Locale.ROOT);

        if (tonesCombined.contains("rose gold") && metalText.contains("rose gold")) {
            pts = 32.0;
            matchedTone = true;
            matchedFactors.add("Metal tone: Rose gold finish aligns with outfit tones");
        } else if ((tonesCombined.contains("gold") || tonesCombined.contains("champagne"))
                && (catalogueService.hasBaseMaterial(p, "Gold") || metalText.contains("yellow gold") || metalText.contains("gold-plated") || metalText.contains("gold-tone"))) {
            pts = 30.0;
            matchedTone = true;
            matchedFactors.add("Metal tone: " + safeOr(p.finish(), "Warm gold") + " complements the outfit palette");
        } else if ((tonesCombined.contains("silver") || tonesCombined.contains("platinum") || tonesCombined.contains("white gold"))
                && (catalogueService.hasBaseMaterial(p, "Silver") || catalogueService.hasBaseMaterial(p, "Platinum")
                || metalText.contains("rhodium") || metalText.contains("white gold") || metalText.contains("platinum") || metalText.contains("silver"))) {
            pts = 30.0;
            matchedTone = true;
            matchedFactors.add("Metal tone: " + safeOr(p.finish(), "Cool silver/platinum") + " harmonizes cleanly");
        } else if (tonesCombined.contains("pearl") && catalogueService.hasBaseMaterial(p, "Pearl")) {
            pts = 28.0;
            matchedTone = true;
            matchedFactors.add("Finish match: Luminous pearl styling suits the outfit");
        }

        if (!matchedTone && !finishes.isEmpty()) {
            for (String f : finishes) {
                String fl = f.toLowerCase(Locale.ROOT);
                if (metalText.contains(fl) || (fl.contains("polish") && metalText.contains("polish"))
                        || (fl.contains("matte") && metalText.contains("matte"))
                        || (fl.contains("antique") && (metalText.contains("antique") || metalText.contains("heritage")))) {
                    pts = Math.max(pts, 24.0);
                    matchedFactors.add("Finish compatibility: " + safeOr(p.finish(), f));
                    break;
                }
            }
        }
        return pts;
    }

    private double scoreColorAndGemstoneHarmony(
            ProductResponse p,
            GeminiService.StructuredOutfitRecognition rec,
            String fullProductText,
            List<String> matchedFactors
    ) {
        double pts = 6.0;
        List<String> colorTokens = new ArrayList<>();
        colorTokens.addAll(rec.dominantColors());
        colorTokens.addAll(rec.secondaryColors());
        colorTokens.addAll(rec.suggestedGemstoneColors());

        String lowerColours = String.join(" ", colorTokens).toLowerCase(Locale.ROOT);
        String prodColourLower = safe(p.colour()).toLowerCase(Locale.ROOT);

        List<String> matchedColors = new ArrayList<>();
        for (String col : rec.suggestedGemstoneColors()) {
            String cl = col.toLowerCase(Locale.ROOT);
            if (cl.length() >= 3 && (fullProductText.contains(cl)
                    || (cl.contains("white") && (prodColourLower.contains("pearl") || prodColourLower.contains("clear") || prodColourLower.contains("silver")))
                    || (cl.contains("clear") && (catalogueService.hasBaseMaterial(p, "Diamond/Stones") || prodColourLower.contains("diamond")))
                    || (cl.contains("gold") && (prodColourLower.contains("gold") || prodColourLower.contains("champagne"))))) {
                matchedColors.add(col);
            }
        }

        if (!matchedColors.isEmpty()) {
            pts = 24.0;
            matchedFactors.add("Stone & colour coordination: Pairs with " + String.join(", ", matchedColors));
            return pts;
        }

        if (catalogueService.hasBaseMaterial(p, "Diamond/Stones")
                && (lowerColours.contains("clear") || lowerColours.contains("white") || lowerColours.contains("diamond") || lowerColours.contains("sparkle"))) {
            pts = 20.0;
            matchedFactors.add("Gemstone versatility: Clear diamond/stone sparkle complements your outfit colours");
        } else if (catalogueService.hasBaseMaterial(p, "Pearl")
                && (lowerColours.contains("pearl") || lowerColours.contains("ivory") || lowerColours.contains("cream")
                || lowerColours.contains("pastel") || lowerColours.contains("royal") || lowerColours.contains("blue") || lowerColours.contains("maroon"))) {
            pts = 20.0;
            matchedFactors.add("Pearl contrast: Creamy pearl lustre balances " + safeColorsList(rec.dominantColors()));
        } else if (catalogueService.hasBaseMaterial(p, "Gold")
                && (lowerColours.contains("gold") || lowerColours.contains("warm") || lowerColours.contains("red")
                || lowerColours.contains("emerald") || lowerColours.contains("royal blue") || lowerColours.contains("ivory"))) {
            pts = 18.0;
            matchedFactors.add("Warm colour pairing: Gold tones brighten " + safeColorsList(rec.dominantColors()));
        } else if ((catalogueService.hasBaseMaterial(p, "Silver") || catalogueService.hasBaseMaterial(p, "Platinum"))
                && (lowerColours.contains("black") || lowerColours.contains("blue") || lowerColours.contains("navy")
                || lowerColours.contains("grey") || lowerColours.contains("white") || lowerColours.contains("pastel"))) {
            pts = 18.0;
            matchedFactors.add("Cool colour pairing: Silver/platinum tone complements " + safeColorsList(rec.dominantColors()));
        }
        return pts;
    }

    private double scoreStyleAndPresence(
            GeminiService.StructuredOutfitRecognition rec,
            String visualPresence,
            String styleText,
            List<String> matchedFactors
    ) {
        double pts = 8.0;
        String aiStyles = (String.join(" ", rec.recommendedJewelleryStyles()) + " " + safe(rec.style())
                + " " + safe(rec.overallAesthetic()) + " " + safe(rec.formality())).toLowerCase(Locale.ROOT);

        if (aiStyles.contains("minimal") || aiStyles.contains("delicate") || aiStyles.contains("subtle")) {
            if ("Minimal".equals(visualPresence) || "Balanced".equals(visualPresence)) {
                pts += 10.0;
                matchedFactors.add("Visual balance: " + visualPresence + " proportions fit the refined outfit aesthetic");
            }
        } else if (aiStyles.contains("statement") || aiStyles.contains("bold") || aiStyles.contains("sculptural")) {
            if ("Statement".equals(visualPresence) || "Balanced".equals(visualPresence)) {
                pts += 10.0;
                matchedFactors.add("Visual presence: " + visualPresence + " silhouette anchors the look cleanly");
            }
        } else if ("Balanced".equals(visualPresence)) {
            pts += 8.0;
        }

        String[] styleKeywords = {"traditional", "heritage", "modern", "contemporary", "architectural", "classic", "delicate", "vintage", "ethnic", "minimal"};
        for (String kw : styleKeywords) {
            if (aiStyles.contains(kw) && styleText.contains(kw)) {
                pts += 6.0;
                matchedFactors.add("Style alignment: Matches " + kw + " aesthetic");
                break;
            }
        }
        return Math.min(24.0, pts);
    }

    private double scoreOutfitAndOccasion(
            ProductResponse p,
            String inferredOutfit,
            String inferredType,
            OutfitPreferenceHint hints,
            List<String> matchedFactors
    ) {
        double pts = 0.0;
        if (inferredOutfit != null && p.outfits().stream().anyMatch(o -> o.equalsIgnoreCase(inferredOutfit))) {
            pts += 11.0;
            matchedFactors.add("Outfit pairing: Tagged for " + inferredOutfit);
        } else if (!p.outfits().isEmpty()) {
            pts += 4.0;
        }

        String effectiveType = hints.preferredOccasion() != null ? hints.preferredOccasion() : inferredType;
        if (effectiveType != null) {
            double typeSat = catalogueService.calculateTypeSatisfaction(effectiveType, p.types());
            if (typeSat >= 1.0) {
                pts += 9.0;
                matchedFactors.add("Occasion fit: Suitable for " + effectiveType);
            } else if (typeSat > 0.0) {
                pts += 9.0 * typeSat;
            }
        } else {
            pts += 4.0;
        }
        return Math.min(20.0, pts);
    }

    private List<RankedCandidate> diversifySelection(List<RankedCandidate> sorted, String explicitCategory) {
        if (sorted.isEmpty()) return List.of();
        if (explicitCategory != null) {
            return sorted.stream().limit(MAX_RECOMMENDATIONS).toList();
        }
        List<RankedCandidate> picked = new ArrayList<>();
        Set<String> pickedIds = new HashSet<>();
        Set<String> pickedCategories = new HashSet<>();

        // Pass 1: top highest-scoring piece from each distinct category first
        for (RankedCandidate cand : sorted) {
            if (picked.size() >= MAX_RECOMMENDATIONS) break;
            String cat = safe(cand.product().category());
            if (pickedCategories.add(cat) && pickedIds.add(cand.product().id())) {
                picked.add(cand);
            }
        }
        // Pass 2: fill remaining slots by highest score
        for (RankedCandidate cand : sorted) {
            if (picked.size() >= MAX_RECOMMENDATIONS) break;
            if (pickedIds.add(cand.product().id())) {
                picked.add(cand);
            }
        }
        return picked;
    }

    private String classifyVisualPresence(ProductResponse p) {
        String combined = (safe(p.styleCharacteristics()) + " " + safe(p.designDetails()) + " "
                + safe(p.description()) + " " + safe(p.dimensions())).toLowerCase(Locale.ROOT);
        if (combined.contains("statement") || combined.contains("choker") || combined.contains("chandbali")
                || combined.contains("jhumka") || combined.contains("collar") || combined.contains("cuff")
                || combined.contains("bold") || combined.contains("tiered")) {
            return "Statement";
        }
        if (combined.contains("minimal") || combined.contains("delicate") || combined.contains("slim")
                || combined.contains("subtle") || combined.contains("sleek") || combined.contains("stud")
                || combined.contains("petite")) {
            return "Minimal";
        }
        return "Balanced";
    }

    private String inferJewelWiseOutfit(GeminiService.StructuredOutfitRecognition rec) {
        String combined = (safe(rec.outfitType()) + " " + safe(rec.style()) + " " + safe(rec.overallAesthetic())
                + " " + safe(rec.suggestedOccasion())).toLowerCase(Locale.ROOT);
        if (combined.contains("ethnic") || combined.contains("saree") || combined.contains("lehenga")
                || combined.contains("kurta") || combined.contains("anarkali") || combined.contains("traditional")
                || combined.contains("festive") || combined.contains("sherwani")) {
            return "Ethnic Wear";
        }
        if (combined.contains("casual") || combined.contains("jeans") || combined.contains("denim")
                || combined.contains("knit") || combined.contains("everyday") || combined.contains("office")
                || combined.contains("work") || combined.contains("shirt")) {
            return "Casual (Jeans & Top)";
        }
        if (combined.contains("evening") || combined.contains("gown") || combined.contains("cocktail")
                || combined.contains("party") || combined.contains("dress") || combined.contains("blazer")
                || combined.contains("formal")) {
            return "Party Wear (Western)";
        }
        return "Casual (Jeans & Top)";
    }

    private String inferJewelWiseType(GeminiService.StructuredOutfitRecognition rec, String userOccasion) {
        if (userOccasion != null) {
            if (userOccasion.equalsIgnoreCase("Traditional/Festive") || userOccasion.equalsIgnoreCase("Partywear")
                    || userOccasion.equalsIgnoreCase("Professional/Work") || userOccasion.equalsIgnoreCase("Daily Wear")) {
                return userOccasion;
            }
        }
        String combined = (safe(rec.formality()) + " " + safe(rec.suggestedOccasion()) + " " + safe(rec.outfitType()))
                .toLowerCase(Locale.ROOT);
        if (combined.contains("festive") || combined.contains("wedding") || combined.contains("traditional") || combined.contains("ceremony")) {
            return "Traditional/Festive";
        }
        if (combined.contains("party") || combined.contains("evening") || combined.contains("cocktail") || combined.contains("gala")) {
            return "Partywear";
        }
        if (combined.contains("work") || combined.contains("office") || combined.contains("business") || combined.contains("corporate")) {
            return "Professional/Work";
        }
        return "Daily Wear";
    }

    private String buildGroundedExplanation(
            ProductResponse p,
            GeminiService.StructuredOutfitRecognition rec,
            String visualPresence,
            String materialIntegrity,
            OutfitPreferenceHint hints
    ) {
        String dominant = safeColorsList(rec.dominantColors());
        String outfitDesc = safeOr(rec.outfitType(), "your outfit").toLowerCase(Locale.ROOT);
        String finishLabel = safeOr(p.finish(), materialIntegrity);

        StringBuilder sb = new StringBuilder();
        sb.append("Complements your ").append(outfitDesc);
        if (!dominant.isBlank()) {
            sb.append(" (dominant tones: ").append(dominant).append(")");
        }
        sb.append(" through its ").append(finishLabel).append(" finish and ").append(safeOr(p.colour(), finishLabel)).append(" colourway. ");

        String pattern = safe(rec.pattern()).toLowerCase(Locale.ROOT);
        if ("Statement".equals(visualPresence)) {
            sb.append("Offers a statement silhouette to anchor the neckline/wrist, drawing from its ").append(safeOr(p.styleCharacteristics(), p.category())).append(". ");
        } else if ("Minimal".equals(visualPresence)) {
            sb.append(pattern.contains("embroider") || !rec.visibleEmbellishments().isEmpty()
                    ? "Provides a clean minimal accent that avoids competing with the garment's visible detailing. "
                    : "Delivers a delicate minimal finish suited to an understated, polished look. ");
        } else {
            sb.append("Strikes a balanced visual scale with ").append(safeOr(p.styleCharacteristics(), "versatile styling")).append(". ");
        }

        if (hints.budget() != null && p.price() != null) {
            BigDecimal saved = hints.budget().subtract(p.price());
            if (saved.compareTo(BigDecimal.ZERO) >= 0) {
                sb.append("Priced at ₹").append(catalogueService.formatInr(p.price()))
                        .append(" (within your ₹").append(catalogueService.formatInr(hints.budget()))
                        .append(" budget).");
            }
        } else {
            sb.append("Craft specification: ").append(materialIntegrity).append(".");
        }
        return sb.toString().trim();
    }

    private String combineTradeoffNote(
            String evalTradeoff,
            ProductResponse p,
            String materialIntegrity,
            String visualPresence
    ) {
        List<String> notes = new ArrayList<>();
        if (evalTradeoff != null && !evalTradeoff.isBlank()) {
            notes.add(evalTradeoff);
        }
        if (p.isGold() && !catalogueService.isSolidGold(p)) {
            notes.add("Gold-plated construction (" + materialIntegrity + ") lowers cost versus solid gold.");
        } else if (catalogueService.hasBaseMaterial(p, "Platinum") && !catalogueService.isSolidPlatinum(p)) {
            notes.add("Platinum-clad/bonded over silver core rather than solid 950 platinum.");
        }
        if ("Statement".equals(visualPresence)) {
            notes.add("Higher visual focal weight than minimal everyday studs or bands.");
        }
        return notes.isEmpty() ? null : String.join(" ", notes);
    }

    private List<TradeoffComparison> buildTradeoffComparisons(
            GeminiService.StructuredOutfitRecognition rec,
            List<ProductResponse> constrainedPool,
            List<RankedCandidate> selected
    ) {
        List<TradeoffComparison> comparisons = new ArrayList<>();

        // 1. Gold-Tone vs Silver/Platinum-Tone
        String tonesLower = String.join(" ", rec.recommendedMetalTones()).toLowerCase(Locale.ROOT);
        boolean prefersGold = tonesLower.contains("gold") || tonesLower.contains("rose gold");
        boolean prefersCool = tonesLower.contains("silver") || tonesLower.contains("platinum") || tonesLower.contains("white gold");
        String dominantStr = safeColorsList(rec.dominantColors());

        Optional<ProductResponse> bestGold = findBestByMaterial(constrainedPool, "Gold");
        Optional<ProductResponse> bestSilverPlat = findBestByMaterial(constrainedPool, "Silver")
                .or(() -> findBestByMaterial(constrainedPool, "Platinum"));

        String metalWinner = prefersGold && !prefersCool
                ? "Gold-Tone Recommended"
                : (prefersCool && !prefersGold ? "Silver / Platinum-Tone Recommended" : "Both Tones Work (Warm vs Cool Contrast)");
        StringBuilder metalSummary = new StringBuilder();
        metalSummary.append(prefersGold
                ? "Warm gold tones reinforce the warmth and richness of " + safeOr(dominantStr, "your outfit") + ". "
                : "Cool silver and platinum finishes create crisp contrast alongside " + safeOr(dominantStr, "your outfit") + ". ");
        bestGold.ifPresent(g -> metalSummary.append("Gold benchmark: ").append(g.name()).append(" (₹")
                .append(catalogueService.formatInr(g.price())).append(", ")
                .append(catalogueService.buildMaterialIntegrityNote(g, catalogueService.isSolidGold(g))).append("). "));
        bestSilverPlat.ifPresent(s -> metalSummary.append("Silver/Platinum benchmark: ").append(s.name()).append(" (₹")
                .append(catalogueService.formatInr(s.price())).append(", ")
                .append(catalogueService.buildMaterialIntegrityNote(s, false)).append(")."));
        comparisons.add(new TradeoffComparison("Gold-Tone vs. Silver/Platinum-Tone", metalWinner, metalSummary.toString().trim()));

        // 2. Minimal vs Statement Jewellery
        boolean hasRichDetail = !rec.visibleEmbellishments().isEmpty()
                || (rec.pattern() != null && (rec.pattern().toLowerCase(Locale.ROOT).contains("embroider")
                || rec.pattern().toLowerCase(Locale.ROOT).contains("print")
                || rec.pattern().toLowerCase(Locale.ROOT).contains("sequin")));
        String scaleWinner = hasRichDetail
                ? "Minimal / Balanced Jewellery Recommended"
                : "Statement or Balanced Pieces Suit Clean Lines";
        String scaleSummary = hasRichDetail
                ? "Because the uploaded outfit already shows " + safeOr(rec.pattern(), "surface detailing")
                + " or embellishments, minimal to balanced pieces add polish without overcrowding the silhouette—whereas statement pieces risk visual competition."
                : "Because the outfit reads with cleaner surfaces (" + safeOr(rec.pattern(), "solid/subtle pattern")
                + "), a statement piece creates an intentional focal point while minimal pieces keep the look understated.";
        comparisons.add(new TradeoffComparison("Minimal vs. Statement Jewellery", scaleWinner, scaleSummary));

        // 3. Gemstone & Pearl Colour Coordination
        String gemsStr = rec.suggestedGemstoneColors().isEmpty()
                ? "Clear/Diamond or Pearl White"
                : String.join(", ", rec.suggestedGemstoneColors());
        String gemSummary = "For " + safeOr(dominantStr, "these outfit tones") + ", " + gemsStr
                + " accents harmonize naturally with " + safeOr(rec.formality(), "the outfit's formality")
                + ". Clear stones/diamonds stay adaptable across outfits, while pearls soften formal silhouettes cleanly.";
        comparisons.add(new TradeoffComparison("Gemstone & Accent Colour Comparison", gemsStr, gemSummary));

        return List.copyOf(comparisons);
    }

    private Optional<ProductResponse> findBestByMaterial(List<ProductResponse> pool, String material) {
        return pool.stream()
                .filter(p -> catalogueService.hasBaseMaterial(p, material))
                .min(Comparator.comparing(ProductResponse::price));
    }

    private String buildNoMatchMessage(
            int totalInStock,
            int constrainedSize,
            OutfitPreferenceHint hints,
            GeminiService.StructuredOutfitRecognition rec
    ) {
        if (totalInStock == 0) {
            return "All JewelWise catalogue items are currently unavailable or out of stock.";
        }
        if (constrainedSize == 0) {
            List<String> active = new ArrayList<>();
            if (hints.budget() != null) active.add("budget ≤ ₹" + catalogueService.formatInr(hints.budget()));
            if (hints.preferredCategory() != null) active.add("category " + hints.preferredCategory());
            if (hints.preferredMaterial() != null) active.add("material " + hints.preferredMaterial());
            return "No in-stock JewelWise pieces matched your strict filters (" + String.join(", ", active)
                    + ") for this " + safeOr(rec.outfitType(), "outfit")
                    + ". Try widening your budget or switching category/material to Any.";
        }
        return "No in-stock catalogue items met the minimum outfit compatibility threshold for the selected criteria. Try relaxing one of the optional filters or using the Preference Finder above.";
    }

    private static String safe(String v) {
        return v == null ? "" : v.trim();
    }

    private static String safeOr(String v, String fallback) {
        return (v == null || v.isBlank()) ? fallback : v.trim();
    }

    private static String safeColorsList(List<String> colors) {
        if (colors == null || colors.isEmpty()) return "";
        return String.join(", ", colors);
    }

    private record RankedCandidate(
            ProductResponse product,
            double score,
            String matchTier,
            String visualPresence,
            String explanation,
            List<String> matchedFactors,
            String tradeoffNote,
            String materialIntegrityNote
    ) {
        OutfitRecommendedItem toItem() {
            return new OutfitRecommendedItem(
                    product,
                    score,
                    matchTier,
                    visualPresence,
                    explanation,
                    matchedFactors,
                    tradeoffNote,
                    materialIntegrityNote
            );
        }
    }
}
