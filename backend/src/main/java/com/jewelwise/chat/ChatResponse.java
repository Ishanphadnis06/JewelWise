package com.jewelwise.chat;

import com.jewelwise.product.ProductResponse;

import java.util.List;

public record ChatResponse(
        String reply,
        List<ProductResponse> suggestions,
        List<QuickLink> quickLinks
) {
    public record QuickLink(String label, String url) {}
}
