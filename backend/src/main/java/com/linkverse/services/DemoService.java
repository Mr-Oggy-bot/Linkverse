package com.linkverse.services;

import com.linkverse.dto.Api.*;
import com.linkverse.entities.*;
import com.linkverse.exceptions.ApiException;
import com.linkverse.repositories.*;
import com.linkverse.strategies.Algorithm;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
public class DemoService {
    private final LinkService service;
    private final LinkRepository links;
    private final ClickRepository clicks;
    private final boolean enabled;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public DemoService(
            LinkService service,
            LinkRepository links,
            ClickRepository clicks,
            org.springframework.jdbc.core.JdbcTemplate jdbc,
            @Value("${app.demo-enabled}") boolean enabled) {
        this.service = service;
        this.links = links;
        this.clicks = clicks;
        this.jdbc = jdbc;
        this.enabled = enabled;
    }

    @Transactional
    public DemoResult seed(UUID owner) {
        if (!enabled) throw ApiException.bad("Demo seeding is disabled");
        jdbc.queryForObject(
                "SELECT pg_advisory_xact_lock(hashtext(?))",
                Object.class,
                "linkverse-demo:" + owner);
        var existing = links.findByOwnerIdAndSyntheticTrue(owner);
        if (!existing.isEmpty())
            return new DemoResult(
                    true,
                    existing.size(),
                    (int) existing.stream().mapToLong(l -> clicks.countByLinkId(l.getId())).sum());
        Random random = new Random(42);
        int count = 0;
        for (int i = 0; i < 6; i++) {
            LinkInput input =
                    new LinkInput(
                            "https://example.com/demo/" + i,
                            "[DEMO] University resource " + (i + 1),
                            i % 2 == 0 ? "Study" : "Campus",
                            null,
                            Algorithm.values()[i % 3],
                            null,
                            null,
                            null,
                            i != 4,
                            false,
                            i == 5 ? Instant.now().minusSeconds(86400) : null,
                            Set.of("synthetic", "demo"));
            var view = service.create(owner, input);
            Link link = links.findById(view.id()).orElseThrow();
            link.markSynthetic();
            for (int j = 0; j < 80 + i * 20; j++) {
                clicks.save(
                        new Click(
                                link.getId(),
                                Instant.now().minusSeconds(random.nextInt(14 * 86400)),
                                List.of("desktop", "mobile", "tablet").get(random.nextInt(3)),
                                List.of("Chrome", "Safari", "Firefox", "Edge")
                                        .get(random.nextInt(4)),
                                List.of("direct", "google.com", "university.example", "github.com")
                                        .get(random.nextInt(4)),
                                List.of(
                                                "India [synthetic]",
                                                "USA [synthetic]",
                                                "UK [synthetic]",
                                                "Germany [synthetic]")
                                        .get(random.nextInt(4)),
                                500000 + random.nextInt(15000000),
                                random.nextInt(10) < 8,
                                true));
                count++;
            }
        }
        return new DemoResult(true, 6, count);
    }
}
