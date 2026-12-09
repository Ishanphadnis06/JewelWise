package com.jewelwise.product;

import java.math.BigDecimal;
import java.util.List;

public record ProductResponse(
        String id,
        String name,
        String category,
        String audience,
        String finish,
        String colour,
        String purityKaratage,
        boolean isGold,
        BigDecimal price,
        String currency,
        String description,
        String designDetails,
        String dimensions,
        String weight,
        String styleCharacteristics,
        String careInstructions,
        String collectionTag,
        boolean illustrativeSpecification,
        String imageUrl,
        boolean available,
        List<String> materials,
        List<String> outfits,
        List<String> types
) {}
