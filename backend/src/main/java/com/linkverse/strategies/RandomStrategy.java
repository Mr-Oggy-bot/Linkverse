package com.linkverse.strategies;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

@Component
public class RandomStrategy implements ShorteningStrategy {
    private final SecureRandom random = new SecureRandom();
    private static final String DIGITS =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    public Algorithm algorithm() {
        return Algorithm.RANDOM;
    }

    public String generate(String url) {
        StringBuilder b = new StringBuilder(8);
        for (int i = 0; i < 8; i++) b.append(DIGITS.charAt(random.nextInt(62)));
        return b.toString();
    }
}
