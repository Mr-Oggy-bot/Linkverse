package com.linkverse.analytics;

import com.linkverse.exceptions.ApiException;
import com.linkverse.repositories.*;
import com.linkverse.services.LinkService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class AnalyticsService {
    public record Bucket(String label, long value) {}

    public record Dashboard(
            String dataset,
            long totalLinks,
            long activeLinks,
            long expiredLinks,
            long totalClicks,
            double cacheHitRatio,
            double averageRedirectLatencyMs,
            List<Bucket> clicksOverTime,
            List<Bucket> popularLinks,
            List<Bucket> devices,
            List<Bucket> browsers,
            List<Bucket> referrers,
            List<Bucket> geography,
            String latencyDefinition) {}

    private final LinkRepository links;
    private final ClickRepository clicks;
    private final LinkService ownership;

    public AnalyticsService(LinkRepository links, ClickRepository clicks, LinkService ownership) {
        this.links = links;
        this.clicks = clicks;
        this.ownership = ownership;
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard(UUID owner, UUID link, String dataset) {
        Boolean demo =
                switch (dataset) {
                    case "real" -> false;
                    case "synthetic" -> true;
                    case "all" -> null;
                    default -> throw ApiException.bad("Dataset must be real, synthetic or all");
                };
        if (link != null) ownership.owned(owner, link);
        var summary = clicks.summary(owner, link, demo);
        Instant now = Instant.now();
        return new Dashboard(
                dataset,
                links.countLinks(owner, demo),
                links.countActive(owner, demo, now),
                links.countExpired(owner, demo, now),
                summary.getTotal(),
                summary.getHitRatio(),
                summary.getLatency(),
                buckets(clicks.timeline(owner, link, demo)),
                buckets(clicks.popular(owner, demo)),
                buckets(clicks.devices(owner, link, demo)),
                buckets(clicks.browsers(owner, link, demo)),
                buckets(clicks.referrers(owner, link, demo)),
                buckets(clicks.countries(owner, link, demo)),
                "Server resolution time through access checks and destination lookup; excludes HTTP transit, click insert/commit and after-commit delivery");
    }

    private List<Bucket> buckets(List<ClickRepository.Bucket> rows) {
        return rows.stream().map(r -> new Bucket(r.getLabel(), r.getValue())).toList();
    }
}
