package com.linkverse.strategies;

public interface ShorteningStrategy {
    Algorithm algorithm();

    String generate(String url);
}
