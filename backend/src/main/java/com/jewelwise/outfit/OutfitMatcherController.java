package com.jewelwise.outfit;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/outfit-matcher")
public class OutfitMatcherController {

    private final OutfitMatcherService outfitMatcherService;

    public OutfitMatcherController(OutfitMatcherService outfitMatcherService) {
        this.outfitMatcherService = outfitMatcherService;
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<OutfitAnalysisResponse> analyzeOutfit(
            @RequestParam(value = "image", required = false) MultipartFile image,
            @RequestParam(value = "budget", required = false) String budgetRaw,
            @RequestParam(value = "preferredCategory", required = false) String preferredCategory,
            @RequestParam(value = "preferredMaterial", required = false) String preferredMaterial,
            @RequestParam(value = "preferredOccasion", required = false) String preferredOccasion
    ) {
        BigDecimal parsedBudget = parseOptionalBudget(budgetRaw);
        OutfitPreferenceHint hints = new OutfitPreferenceHint(
                parsedBudget,
                preferredCategory,
                preferredMaterial,
                preferredOccasion
        );
        return ResponseEntity.ok(outfitMatcherService.analyzeOutfit(image, hints));
    }

    private static BigDecimal parseOptionalBudget(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim().replace(",", ""));
        } catch (NumberFormatException ex) {
            throw new OutfitMatcherException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_BUDGET",
                    "Optional maximum budget must be a valid number in INR.",
                    false
            );
        }
    }
}
