package com.linkverse.utilities;

import com.linkverse.exceptions.ApiException;

import java.net.*;

public final class Urls {
    private Urls() {}

    public static String validate(String value) {
        try {
            if (value == null
                    || value.length() > 2048
                    || value.chars()
                            .anyMatch(c -> Character.isISOControl(c) || Character.isWhitespace(c)))
                throw new IllegalArgumentException();
            URI uri = new URI(value);
            if (!("https".equalsIgnoreCase(uri.getScheme())
                            || "http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getPort() > 65535) throw new IllegalArgumentException();
            String normalized = uri.toASCIIString();
            if (normalized.length() > 2048) throw new IllegalArgumentException();
            return normalized;
        } catch (Exception e) {
            throw ApiException.bad(
                    "URL must be an absolute HTTP(S) URL with a host and no credentials or whitespace");
        }
    }

    public static String optional(String value) {
        return value == null || value.isBlank() ? null : validate(value);
    }

    public static String referrer(String value) {
        try {
            String host = new URI(value).getHost();
            return host == null ? "direct" : host.substring(0, Math.min(255, host.length()));
        } catch (Exception e) {
            return "direct";
        }
    }
}
