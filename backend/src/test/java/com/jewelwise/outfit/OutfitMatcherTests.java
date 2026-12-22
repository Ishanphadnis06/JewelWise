package com.jewelwise.outfit;

import com.jewelwise.chat.ChatCatalogueService;
import com.jewelwise.chat.GeminiConfig;
import com.jewelwise.chat.GeminiService;
import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "gemini.api-key=",
        "gemini.model=gemini-4-hydrogen"
})
@AutoConfigureMockMvc
class OutfitMatcherTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OutfitImageValidator imageValidator;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ChatCatalogueService catalogueService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private static byte[] samplePngBytes() {
        return new byte[]{
                (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 'I', 'H', 'D', 'R',
                0x00, 0x00, 0x00, 0x02, 0x00, 0x00, 0x00, 0x02
        };
    }

    private static byte[] sampleJpegBytes() {
        return new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
                0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01,
                0x01, 0x01, 0x00, 0x48, 0x00, 0x48, (byte) 0xFF, (byte) 0xD9
        };
    }

    private static byte[] sampleWebpBytes() {
        return new byte[]{
                'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00,
                'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
        };
    }

    private static String geminiOutfitCandidateJson(double confidence, String uncertaintyNote) {
        String noteJson = uncertaintyNote == null ? "null" : "\"" + uncertaintyNote.replace("\"", "\\\"") + "\"";
        String innerJson = """
                {
                  "outfitType": "Emerald green embroidered silk saree",
                  "dominantColors": ["Emerald Green", "Gold"],
                  "secondaryColors": ["Ivory"],
                  "overallAesthetic": "Regal Heritage Traditional",
                  "style": "Traditional",
                  "pattern": "Zari brocade and floral embroidery",
                  "visibleEmbellishments": ["Zari work", "Sequin border"],
                  "formality": "Festive Formal",
                  "suggestedOccasion": "Traditional/Festive",
                  "recommendedJewelleryStyles": ["Statement", "Traditional"],
                  "recommendedMetalTones": ["Gold", "Pearl"],
                  "suitableFinishes": ["Antique Gold", "High-Polish Gold"],
                  "suggestedGemstoneColors": ["Clear/Diamond", "Pearl White"],
                  "stylingSuggestions": [
                    "Pair a gold-toned necklace to echo the zari border",
                    "Balance detailed sleeves with structured earrings"
                  ],
                  "confidence": %s,
                  "uncertaintyNote": %s
                }
                """.formatted(confidence, noteJson);

        String escapedInner = innerJson
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n");

        return """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          { "text": "%s" }
                        ]
                      }
                    }
                  ]
                }
                """.formatted(escapedInner);
    }

    // ---------------------------------------------------------
    // 1. Controller & Validation via MockMvc
    // ---------------------------------------------------------

    @Test
    void endpointRejectsMissingEmptyOversizedUnsupportedAndCorruptUploads() throws Exception {
        // Missing image part -> 400 MISSING_IMAGE
        mockMvc.perform(multipart("/api/outfit-matcher/analyze"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_IMAGE"));

        // Empty file -> 400 EMPTY_IMAGE
        MockMultipartFile emptyFile = new MockMultipartFile(
                "image", "outfit.jpg", "image/jpeg", new byte[0]);
        mockMvc.perform(multipart("/api/outfit-matcher/analyze").file(emptyFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_IMAGE"));

        // Unsupported SVG MIME/extension -> 415 UNSUPPORTED_MEDIA_TYPE
        MockMultipartFile svgFile = new MockMultipartFile(
                "image", "outfit.svg", "image/svg+xml", "<svg></svg>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/outfit-matcher/analyze").file(svgFile))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));

        // Spoofed/corrupt PNG (plain text pretending to be image/png) -> 400 INVALID_IMAGE
        MockMultipartFile spoofedFile = new MockMultipartFile(
                "image", "outfit.png", "image/png", "not-actually-an-image-payload".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/outfit-matcher/analyze").file(spoofedFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"));

        // Extension/bytes mismatch (JPEG bytes renamed to .png) -> 400 INVALID_IMAGE
        MockMultipartFile mismatchedExt = new MockMultipartFile(
                "image", "outfit.png", "image/png", sampleJpegBytes());
        mockMvc.perform(multipart("/api/outfit-matcher/analyze").file(mismatchedExt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"));

        // Oversized (> 5 MB) -> 413 FILE_TOO_LARGE
        byte[] tooBig = new byte[(int) OutfitImageValidator.MAX_IMAGE_BYTES + 128];
        System.arraycopy(samplePngBytes(), 0, tooBig, 0, samplePngBytes().length);
        MockMultipartFile bigFile = new MockMultipartFile(
                "image", "large-outfit.png", "image/png", tooBig);
        mockMvc.perform(multipart("/api/outfit-matcher/analyze").file(bigFile))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
    }

    @Test
    void endpointRejectsInvalidBudgetAndReturnsCleanUnavailableWhenGeminiNotConfigured() throws Exception {
        MockMultipartFile validPng = new MockMultipartFile(
                "image", "saree.png", "image/png", samplePngBytes());

        // Non-numeric budget -> 400 INVALID_BUDGET
        mockMvc.perform(multipart("/api/outfit-matcher/analyze")
                        .file(validPng)
                        .param("budget", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_BUDGET"));

        // Negative budget -> 400 INVALID_BUDGET
        mockMvc.perform(multipart("/api/outfit-matcher/analyze")
                        .file(validPng)
                        .param("budget", "-500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_BUDGET"));

        // Valid upload without configured Gemini key -> honest 503 AI_NOT_CONFIGURED + fallbackAvailable=true
        mockMvc.perform(multipart("/api/outfit-matcher/analyze")
                        .file(validPng)
                        .param("budget", "15000")
                        .param("preferredMaterial", "gold"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_NOT_CONFIGURED"))
                .andExpect(jsonPath("$.fallbackAvailable").value(true));
    }

    // ---------------------------------------------------------
    // 2. Validator Magic Byte Checks (JPG / PNG / WEBP)
    // ---------------------------------------------------------

    @Test
    void imageValidatorDetectsActualFormatsInMemory() {
        MockMultipartFile jpg = new MockMultipartFile("image", "look.jpeg", "image/jpeg", sampleJpegBytes());
        OutfitImageValidator.ValidatedImage validatedJpg = imageValidator.validate(jpg);
        assertEquals("image/jpeg", validatedJpg.detectedMimeType());
        assertEquals("jpg", validatedJpg.detectedExtension());

        MockMultipartFile png = new MockMultipartFile("image", "look.png", "application/octet-stream", samplePngBytes());
        OutfitImageValidator.ValidatedImage validatedPng = imageValidator.validate(png);
        assertEquals("image/png", validatedPng.detectedMimeType());
        assertEquals("png", validatedPng.detectedExtension());

        MockMultipartFile webp = new MockMultipartFile("image", "look.webp", "image/webp", sampleWebpBytes());
        OutfitImageValidator.ValidatedImage validatedWebp = imageValidator.validate(webp);
        assertEquals("image/webp", validatedWebp.detectedMimeType());
        assertEquals("webp", validatedWebp.detectedExtension());
    }

    // ---------------------------------------------------------
    // 3. Multimodal Gemini Payload & Real Catalogue Matching
    // ---------------------------------------------------------

    @Test
    void sendsActualImageBytesToGeminiAndMatchesRealInStockCatalogueWithExplanations() throws Exception {
        byte[] jpegBytes = sampleJpegBytes();
        String expectedBase64 = Base64.getEncoder().encodeToString(jpegBytes);

        GeminiConfig config = new GeminiConfig("unit-test-gemini-key", "gemini-4-hydrogen");
        AtomicReference<String> capturedUrl = new AtomicReference<>();
        AtomicReference<String> capturedKeyHeader = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        GeminiService.GeminiTransport mockTransport = (url, headers, body, timeout) -> {
            capturedUrl.set(url);
            capturedKeyHeader.set(headers.get("x-goog-api-key"));
            capturedBody.set(body);
            return new GeminiService.TransportResponse(200, geminiOutfitCandidateJson(0.91, null));
        };

        GeminiService geminiService = new GeminiService(config, mockTransport);
        OutfitMatcherService matcherService = new OutfitMatcherService(
                imageValidator, geminiService, productRepository, catalogueService);

        MockMultipartFile file = new MockMultipartFile(
                "image", "emerald-saree.jpg", "image/jpeg", jpegBytes);
        OutfitPreferenceHint hints = new OutfitPreferenceHint(
                new BigDecimal("25000"),
                null,
                "Gold",
                "Traditional/Festive"
        );

        OutfitAnalysisResponse response = matcherService.analyzeOutfit(file, hints);

        // Verify actual multimodal payload sent to Gemini with API key in header only
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent",
                capturedUrl.get());
        assertEquals("unit-test-gemini-key", capturedKeyHeader.get());
        assertFalse(capturedUrl.get().contains("unit-test-gemini-key"));

        JsonNode sentPayload = jsonMapper.readTree(capturedBody.get());
        JsonNode parts = sentPayload.path("contents").get(0).path("parts");
        assertEquals(2, parts.size());
        assertTrue(parts.get(0).path("text").asString("").contains("Max Budget"));
        assertEquals("image/jpeg", parts.get(1).path("inlineData").path("mimeType").asString(""));
        assertEquals(expectedBase64, parts.get(1).path("inlineData").path("data").asString(""));
        assertEquals("application/json", sentPayload.path("generationConfig").path("responseMimeType").asString(""));

        // Verify structured recognition fields returned cleanly
        assertTrue(response.aiPowered());
        assertEquals("gemini-4-hydrogen", response.model());
        assertEquals("Emerald green embroidered silk saree", response.recognition().outfitType());
        assertEquals(List.of("Emerald Green", "Gold"), response.recognition().dominantColors());
        assertEquals(0.91, response.recognition().confidence());
        assertNull(response.recognition().uncertaintyNote());

        // Verify recommendations strictly reference real in-stock DB products & respect budget/material
        assertTrue(response.matchesFound());
        assertFalse(response.recommendations().isEmpty());
        Set<String> realCatalogueIds = productRepository.search(null, null, null, null, null, null, null, null, null)
                .stream().map(ProductResponse::id).collect(Collectors.toSet());

        for (OutfitAnalysisResponse.OutfitRecommendedItem item : response.recommendations()) {
            assertTrue(realCatalogueIds.contains(item.product().id()),
                    "Recommended product ID must exist in database catalogue");
            assertTrue(item.product().available() && item.product().stockQuantity() > 0,
                    "Recommended product must be available & in stock");
            assertTrue(item.product().price().compareTo(new BigDecimal("25000")) <= 0,
                    "Budget constraint must be respected");
            assertTrue(catalogueService.hasBaseMaterial(item.product(), "Gold"),
                    "Preferred material constraint must be respected");
            assertTrue(item.matchScore() >= 35.0);
            assertNotNull(item.explanation());
            assertFalse(item.explanation().isBlank());
            assertFalse(item.matchedFactors().isEmpty());
            assertNotNull(item.materialIntegrityNote());
        }

        // Verify 3 structured trade-off comparisons included
        assertEquals(3, response.tradeoffComparisons().size());
    }

    @Test
    void excludesZeroStockOrDeactivatedProductsFromRecommendations() {
        GeminiConfig config = new GeminiConfig("unit-test-gemini-key", "gemini-4-hydrogen");
        GeminiService geminiService = new GeminiService(config, (url, headers, body, timeout) ->
                new GeminiService.TransportResponse(200, geminiOutfitCandidateJson(0.88, null)));
        OutfitMatcherService matcherService = new OutfitMatcherService(
                imageValidator, geminiService, productRepository, catalogueService);

        MockMultipartFile png = new MockMultipartFile("image", "look.png", "image/png", samplePngBytes());

        Integer origStock = jdbcTemplate.queryForObject(
                "SELECT stock_quantity FROM products WHERE product_id = 'RIN-001'", Integer.class);
        try {
            jdbcTemplate.update("UPDATE products SET stock_quantity = 0 WHERE product_id = 'RIN-001'");

            OutfitAnalysisResponse response = matcherService.analyzeOutfit(
                    png, new OutfitPreferenceHint(null, "Rings", null, null));

            assertTrue(response.recommendations().stream()
                    .noneMatch(r -> "RIN-001".equals(r.product().id())),
                    "Out-of-stock RIN-001 must never be recommended");
        } finally {
            jdbcTemplate.update("UPDATE products SET stock_quantity = ? WHERE product_id = 'RIN-001'",
                    origStock == null ? 25 : origStock);
        }
    }

    @Test
    void returnsHonestNoMatchAndLowConfidenceUncertaintyWhenAppropriate() {
        GeminiConfig config = new GeminiConfig("unit-test-gemini-key", "gemini-4-hydrogen");
        GeminiService geminiService = new GeminiService(config, (url, headers, body, timeout) ->
                new GeminiService.TransportResponse(
                        200,
                        geminiOutfitCandidateJson(0.42, "Dim lighting obscures exact fabric weave.")
                ));
        OutfitMatcherService matcherService = new OutfitMatcherService(
                imageValidator, geminiService, productRepository, catalogueService);

        MockMultipartFile png = new MockMultipartFile("image", "dim.png", "image/png", samplePngBytes());
        OutfitAnalysisResponse response = matcherService.analyzeOutfit(
                png, new OutfitPreferenceHint(new BigDecimal("50"), "Rings", "Platinum", null));

        assertEquals(0.42, response.recognition().confidence());
        assertEquals("Dim lighting obscures exact fabric weave.", response.recognition().uncertaintyNote());
        assertFalse(response.matchesFound());
        assertTrue(response.recommendations().isEmpty());
        assertNotNull(response.noMatchMessage());
        assertTrue(response.noMatchMessage().toLowerCase().contains("budget"));
    }

    // ---------------------------------------------------------
    // 4. Gemini Error Mapping (No Fake Recognition Ever Returned)
    // ---------------------------------------------------------

    @Test
    void handlesGeminiMalformedTimeoutRateLimitAndAuthErrorsWithoutFakeResults() {
        GeminiConfig config = new GeminiConfig("secret-key-should-never-leak", "gemini-4-hydrogen");
        MockMultipartFile png = new MockMultipartFile("image", "look.png", "image/png", samplePngBytes());

        // 1. Malformed JSON response -> 502 AI_INVALID_RESPONSE
        OutfitMatcherService malformedService = new OutfitMatcherService(
                imageValidator,
                new GeminiService(config, (u, h, b, t) -> new GeminiService.TransportResponse(200, "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"not json\"}]}}]}")),
                productRepository,
                catalogueService
        );
        OutfitMatcherException malformedEx = assertThrows(OutfitMatcherException.class,
                () -> malformedService.analyzeOutfit(png, OutfitPreferenceHint.empty()));
        assertEquals(HttpStatus.BAD_GATEWAY, malformedEx.getStatus());
        assertEquals("AI_INVALID_RESPONSE", malformedEx.getCode());
        assertTrue(malformedEx.isFallbackAvailable());
        assertFalse(malformedEx.getMessage().contains("secret-key-should-never-leak"));

        // 2. Timeout -> 504 AI_TIMEOUT
        OutfitMatcherService timeoutService = new OutfitMatcherService(
                imageValidator,
                new GeminiService(config, (u, h, b, t) -> {
                    throw new HttpTimeoutException("timed out");
                }),
                productRepository,
                catalogueService
        );
        OutfitMatcherException timeoutEx = assertThrows(OutfitMatcherException.class,
                () -> timeoutService.analyzeOutfit(png, OutfitPreferenceHint.empty()));
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, timeoutEx.getStatus());
        assertEquals("AI_TIMEOUT", timeoutEx.getCode());
        assertTrue(timeoutEx.isFallbackAvailable());

        // 3. Rate limit (429) -> 429 AI_RATE_LIMITED
        OutfitMatcherService rateLimitService = new OutfitMatcherService(
                imageValidator,
                new GeminiService(config, (u, h, b, t) -> new GeminiService.TransportResponse(429, "{}")),
                productRepository,
                catalogueService
        );
        OutfitMatcherException rateEx = assertThrows(OutfitMatcherException.class,
                () -> rateLimitService.analyzeOutfit(png, OutfitPreferenceHint.empty()));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, rateEx.getStatus());
        assertEquals("AI_RATE_LIMITED", rateEx.getCode());

        // 4. Auth failure (401/403) -> 502 AI_AUTH_ERROR
        OutfitMatcherService authFailService = new OutfitMatcherService(
                imageValidator,
                new GeminiService(config, (u, h, b, t) -> new GeminiService.TransportResponse(403, "{}")),
                productRepository,
                catalogueService
        );
        OutfitMatcherException authEx = assertThrows(OutfitMatcherException.class,
                () -> authFailService.analyzeOutfit(png, OutfitPreferenceHint.empty()));
        assertEquals(HttpStatus.BAD_GATEWAY, authEx.getStatus());
        assertEquals("AI_AUTH_ERROR", authEx.getCode());
        assertFalse(authEx.getMessage().contains("secret-key-should-never-leak"));
    }
}
