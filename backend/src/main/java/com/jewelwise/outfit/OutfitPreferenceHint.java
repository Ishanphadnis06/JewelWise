package com.jewelwise.outfit;

import java.math.BigDecimal;

public record OutfitPreferenceHint(
        BigDecimal budget,
        String preferredCategory,
        String preferredMaterial,
        String preferredOccasion
) {
    public static OutfitPreferenceHint empty() {
        return new OutfitPreferenceHint(null, null, null, null);
    }

    public boolean hasAnyHint() {
        return (budget != null && budget.compareTo(BigDecimal.ZERO) > 0)
                || (preferredCategory != null && !preferredCategory.isBlank())
                || (preferredMaterial != null && !preferredMaterial.isBlank())
                || (preferredOccasion != null && !preferredOccasion.isBlank());
    }
}
