package com.jewelwise.chat;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.jewelwise.product.ProductResponse;

import java.util.List;

public record ChatResponse(
        String reply,
        List<ProductResponse> suggestions,
        List<QuickLink> quickLinks,
        String mode,
        String model,
        List<RecommendedItem> recommendedItems,
        String tradeoffSummary,
        List<String> followUpPrompts,
        String notice,
        String intent,
        String referenceProductId
) {
    public ChatResponse(
            String reply,
            List<ProductResponse> suggestions,
            List<QuickLink> quickLinks
    ) {
        this(reply, suggestions, quickLinks, "fallback", "catalogue-fallback", List.of(), null, List.of(), null, null, null);
    }

    public ChatResponse(
            String reply,
            List<ProductResponse> suggestions,
            List<QuickLink> quickLinks,
            String mode,
            String model,
            List<RecommendedItem> recommendedItems,
            String tradeoffSummary,
            List<String> followUpPrompts,
            String notice
    ) {
        this(reply, suggestions, quickLinks, mode, model, recommendedItems, tradeoffSummary, followUpPrompts, notice, null, null);
    }

    public ChatResponse {
        suggestions = suggestions == null ? List.of() : List.copyOf(suggestions);
        quickLinks = quickLinks == null ? List.of() : List.copyOf(quickLinks);
        mode = (mode == null || mode.isBlank()) ? "fallback" : mode;
        recommendedItems = recommendedItems == null ? List.of() : List.copyOf(recommendedItems);
        followUpPrompts = followUpPrompts == null ? List.of() : List.copyOf(followUpPrompts);
    }

    @JsonProperty("aiPowered")
    public boolean aiPowered() {
        return "gemini".equalsIgnoreCase(mode);
    }

    public record QuickLink(String label, String url) {}

    public record RecommendedItem(
            ProductResponse product,
            Double matchScore,
            String matchTier,
            String tierLabel,
            String reason,
            String tradeoffNote,
            String materialIntegrityNote
    ) {}
}
