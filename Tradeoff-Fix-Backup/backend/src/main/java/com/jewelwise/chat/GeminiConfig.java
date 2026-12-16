package com.jewelwise.chat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class GeminiConfig {

    public static final String DEFAULT_MODEL = "gemini-4-hydrogen";
    public static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private final String apiKey;
    private final String model;
    private final String baseUrl;
    private final Duration connectTimeout;
    private final Duration requestTimeout;
    private final int maxHistoryMessages;
    private final int maxCatalogueCandidates;

    @Autowired
    public GeminiConfig(
            @Value("${gemini.api-key:${GEMINI_API_KEY:}}") String apiKey,
            @Value("${gemini.model:${GEMINI_MODEL:" + DEFAULT_MODEL + "}}") String model,
            @Value("${gemini.base-url:" + DEFAULT_BASE_URL + "}") String baseUrl,
            @Value("${gemini.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${gemini.request-timeout-ms:28000}") long requestTimeoutMs,
            @Value("${gemini.max-history-messages:10}") int maxHistoryMessages,
            @Value("${gemini.max-catalogue-candidates:14}") int maxCatalogueCandidates
    ) {
        this.apiKey = normalize(apiKey);
        String resolvedModel = normalize(model);
        this.model = resolvedModel.isEmpty() ? DEFAULT_MODEL : resolvedModel;
        String resolvedBaseUrl = normalize(baseUrl);
        this.baseUrl = resolvedBaseUrl.isEmpty()
                ? DEFAULT_BASE_URL
                : resolvedBaseUrl.replaceAll("/+$", "");
        this.connectTimeout = Duration.ofMillis(Math.clamp(connectTimeoutMs, 1000L, 15000L));
        this.requestTimeout = Duration.ofMillis(Math.clamp(requestTimeoutMs, 3000L, 60000L));
        this.maxHistoryMessages = Math.clamp(maxHistoryMessages, 2, 20);
        this.maxCatalogueCandidates = Math.clamp(maxCatalogueCandidates, 4, 24);
    }

    public GeminiConfig(String apiKey, String model) {
        this(apiKey, model, DEFAULT_BASE_URL, 5000L, 28000L, 10, 14);
    }

    public boolean isConfigured() {
        return !apiKey.isBlank() && !"MY_GEMINI_API_KEY".equalsIgnoreCase(apiKey);
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getModel() {
        return model;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public Duration getRequestTimeout() {
        return requestTimeout;
    }

    public int getMaxHistoryMessages() {
        return maxHistoryMessages;
    }

    public int getMaxCatalogueCandidates() {
        return maxCatalogueCandidates;
    }

    public String buildGenerateContentEndpoint() {
        return baseUrl + "/models/" + model + ":generateContent";
    }

    private static String normalize(String raw) {
        if (raw == null) return "";
        return raw.trim();
    }
}
