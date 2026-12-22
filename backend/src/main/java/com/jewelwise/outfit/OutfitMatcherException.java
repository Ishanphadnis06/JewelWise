package com.jewelwise.outfit;

import org.springframework.http.HttpStatus;

public class OutfitMatcherException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final boolean fallbackAvailable;

    public OutfitMatcherException(HttpStatus status, String code, String message, boolean fallbackAvailable) {
        super(message);
        this.status = status;
        this.code = code;
        this.fallbackAvailable = fallbackAvailable;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public boolean isFallbackAvailable() {
        return fallbackAvailable;
    }
}
