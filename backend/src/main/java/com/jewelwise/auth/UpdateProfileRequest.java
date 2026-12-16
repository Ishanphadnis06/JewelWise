package com.jewelwise.auth;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateProfileRequest(
        @NotBlank(message = "Full name is required.")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters.")
        String fullName,

        @Pattern(regexp = "^$|^[0-9]{10}$", message = "Phone number must be 10 digits.")
        String phone,

        @Size(max = 500, message = "Default address cannot exceed 500 characters.")
        String defaultAddress,

        @Size(max = 80, message = "City cannot exceed 80 characters.")
        String city,

        @Size(max = 80, message = "State cannot exceed 80 characters.")
        String state,

        @Pattern(regexp = "^$|^[0-9]{6}$", message = "PIN code must be 6 digits.")
        String pincode,

        @Size(max = 60)
        String preferredMaterial,

        @Size(max = 40)
        String preferredCategory,

        @Size(max = 60)
        String preferredOutfit,

        @Size(max = 60)
        String preferredType,

        @DecimalMin(value = "0.0", inclusive = true, message = "Preferred budget must be zero or positive.")
        BigDecimal preferredBudget
) {}
