package com.jewelwise.auth;

import java.math.BigDecimal;

public record UserProfileResponse(
        long userId,
        String fullName,
        String email,
        String phone,
        String role,
        String defaultAddress,
        String city,
        String state,
        String pincode,
        String preferredMaterial,
        String preferredCategory,
        String preferredOutfit,
        String preferredType,
        BigDecimal preferredBudget,
        boolean active,
        String createdAt
) {}
