package com.linkverse;

import static org.assertj.core.api.Assertions.*;

import com.linkverse.exceptions.ApiException;
import com.linkverse.strategies.*;
import com.linkverse.utilities.Urls;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.*;

class StrategyAndValidationTest {
    @Test
    void base62Boundaries() {
        assertThat(Base62Strategy.encode(0)).isEqualTo("0");
        assertThat(Base62Strategy.encode(61)).isEqualTo("z");
        assertThat(Base62Strategy.encode(62)).isEqualTo("10");
        assertThatThrownBy(() -> Base62Strategy.encode(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void randomAndHashProduceDistinctAlphanumericCodes() {
        for (ShorteningStrategy strategy : List.of(new RandomStrategy(), new HashStrategy())) {
            Set<String> codes = new HashSet<>();
            for (int i = 0; i < 10000; i++)
                assertThat(codes.add(strategy.generate("https://example.com"))).isTrue();
            assertThat(codes).allMatch(s -> s.matches("[A-Za-z0-9]+"));
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "javascript:alert(1)",
                "data:text/html,hello",
                "file:///etc/passwd",
                "ftp://example.com",
                "https://user:secret@example.com",
                "https://example.com\r\nX:yes",
                "/relative",
                "https://",
                "https://example.com:99999"
            })
    void rejectsUnsafeUrls(String url) {
        assertThatThrownBy(() -> Urls.validate(url)).isInstanceOf(ApiException.class);
    }

    @Test
    void stripsReferrerPathsAndAcceptsHttpUrls() {
        assertThat(Urls.validate("https://example.com/a?b=1#x"))
                .isEqualTo("https://example.com/a?b=1#x");
        assertThat(Urls.referrer("https://search.example/private?q=secret"))
                .isEqualTo("search.example");
    }
}
