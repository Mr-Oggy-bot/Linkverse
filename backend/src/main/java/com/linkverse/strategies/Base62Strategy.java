package com.linkverse.strategies;

import com.linkverse.repositories.LinkRepository;

import org.springframework.stereotype.Component;

@Component
public class Base62Strategy implements ShorteningStrategy {
    private static final String DIGITS =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private final LinkRepository links;

    public Base62Strategy(LinkRepository links) {
        this.links = links;
    }

    public Algorithm algorithm() {
        return Algorithm.BASE62;
    }

    public String generate(String url) {
        return encode(links.nextSequence());
    }

    public static String encode(long value) {
        if (value < 0) throw new IllegalArgumentException("Base62 input must be nonnegative");
        if (value == 0) return "0";
        StringBuilder result = new StringBuilder();
        while (value > 0) {
            result.append(DIGITS.charAt((int) (value % 62)));
            value /= 62;
        }
        return result.reverse().toString();
    }
}
