package com.linkverse.strategies;

import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class StrategyRegistry {
    private final Map<Algorithm, ShorteningStrategy> strategies = new EnumMap<>(Algorithm.class);

    public StrategyRegistry(List<ShorteningStrategy> implementations) {
        implementations.forEach(s -> strategies.put(s.algorithm(), s));
    }

    public ShorteningStrategy get(Algorithm algorithm) {
        return strategies.get(algorithm == null ? Algorithm.BASE62 : algorithm);
    }
}
