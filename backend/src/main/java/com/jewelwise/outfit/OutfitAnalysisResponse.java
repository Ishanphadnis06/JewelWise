package com.jewelwise.outfit;

import com.jewelwise.product.ProductResponse;

import java.math.BigDecimal;
import java.util.List;

public record OutfitAnalysisResponse(
        boolean aiPowered,
        String model,
        OutfitRecognitionDto recognition,
        List<OutfitRecommendedItem> recommendations,
        List<TradeoffComparison> tradeoffComparisons,
        boolean matchesFound,
        String noMatchMessage,
        int totalCatalogueEvaluated,
        int eligibleInStockCount,
        AppliedPreferencesDto appliedPreferences
) {
    public record OutfitRecognitionDto(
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

    public record OutfitRecommendedItem(
            ProductResponse product,
            double matchScore,
            String matchTier,
            String visualPresence,
            String explanation,
            List<String> matchedFactors,
            String tradeoffNote,
            String materialIntegrityNote
    ) {}

    public record TradeoffComparison(
            String topic,
            String winner,
            String summary
    ) {}

    public record AppliedPreferencesDto(
            BigDecimal budget,
            String preferredCategory,
            String preferredMaterial,
            String preferredOccasion
    ) {}
}
