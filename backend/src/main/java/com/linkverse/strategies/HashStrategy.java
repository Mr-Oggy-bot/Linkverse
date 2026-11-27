package com.linkverse.strategies;

import com.linkverse.utilities.Hashes;

import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.util.UUID;

@Component
public class HashStrategy implements ShorteningStrategy {
    public Algorithm algorithm() {
        return Algorithm.HASH;
    }

    public String generate(String url) {
        // Salt permits retries and multiple independent links to the same destination.
        long value =
                new BigInteger(Hashes.sha256(url + UUID.randomUUID()).substring(0, 15), 16)
                        .longValue();
        return Base62Strategy.encode(value);
    }
}
