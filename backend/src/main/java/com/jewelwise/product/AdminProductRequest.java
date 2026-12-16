package com.jewelwise.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record AdminProductRequest(
        @Size(max = 20, message = "Product ID cannot exceed 20 characters.")
        String id,

        @NotBlank(message = "Product name is required.")
        @Size(min = 2, max = 120, message = "Product name must be between 2 and 120 characters.")
        String name,

        @NotBlank(message = "Category is required.")
        String category,

        @NotBlank(message = "Audience is required.")
        String audience,

        @Size(max = 80)
        String finish,

        @Size(max = 160)
        String colour,

        @Size(max = 200)
        String purityKaratage,

        Boolean isGold,

        @NotNull(message = "Price is required.")
        @DecimalMin(value = "1.00", message = "Price must be at least ₹1.")
        BigDecimal price,

        @NotBlank(message = "Description is required.")
        @Size(min = 10, max = 2000, message = "Description must be between 10 and 2000 characters.")
        String description,

        @Size(max = 2000)
        String designDetails,

        @Size(max = 255)
        String dimensions,

        @Size(max = 80)
        String weight,

        @Size(max = 255)
        String styleCharacteristics,

        @Size(max = 2000)
        String careInstructions,

        String collectionTag,

        @Size(max = 500)
        String imageUrl,

        Boolean available,

        @Min(value = 0, message = "Stock quantity cannot be negative.")
        Integer stockQuantity,

        List<String> materials,
        List<String> outfits,
        List<String> types
) {}
