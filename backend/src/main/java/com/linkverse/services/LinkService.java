package com.linkverse.services;

import com.linkverse.analytics.TrafficHub;
import com.linkverse.dto.Api.*;
import com.linkverse.entities.Link;
import com.linkverse.exceptions.ApiException;
import com.linkverse.repositories.LinkRepository;
import com.linkverse.strategies.*;
import com.linkverse.utilities.Urls;

import jakarta.persistence.criteria.Predicate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class LinkService {
    private final LinkRepository links;
    private final StrategyRegistry strategies;
    private final PasswordEncoder passwords;
    private final ApplicationEventPublisher events;
    private final JdbcTemplate jdbc;
    private final String base;

    public LinkService(
            LinkRepository links,
            StrategyRegistry strategies,
            PasswordEncoder passwords,
            ApplicationEventPublisher events,
            JdbcTemplate jdbc,
            @Value("${app.base-url}") String base) {
        this.links = links;
        this.strategies = strategies;
        this.passwords = passwords;
        this.events = events;
        this.jdbc = jdbc;
        this.base = base.replaceAll("/+$", "");
    }

    @Transactional
    public LinkView create(UUID owner, LinkInput input) {
        String target = Urls.validate(input.targetUrl());
        ShorteningStrategy strategy = strategies.get(input.algorithm());
        boolean custom = input.alias() != null;
        for (int attempt = 0; attempt < 12; attempt++) {
            String code = custom ? input.alias() : strategy.generate(target);
            // A PostgreSQL advisory transaction lock closes the check/insert race without poisoning
            // a transaction on unique violations.
            jdbc.queryForObject(
                    "SELECT pg_advisory_xact_lock(hashtext(?))",
                    Object.class,
                    "linkverse-code:" + code);
            if (links.existsByCode(code)) {
                if (custom)
                    throw new ApiException(
                            HttpStatus.CONFLICT, "ALIAS_TAKEN", "Custom alias is already used");
                continue;
            }
            Link link = new Link(owner, code, strategy.algorithm().name());
            configure(link, input);
            links.saveAndFlush(link);
            return LinkView.from(link, base);
        }
        throw new ApiException(
                HttpStatus.CONFLICT, "COLLISION_LIMIT", "Could not allocate a code; retry");
    }

    private void configure(Link link, LinkInput input) {
        String password = null;
        if (input.password() != null) {
            AuthService.checkPasswordBytes(input.password());
            password = passwords.encode(input.password());
        }
        link.configure(
                Urls.validate(input.targetUrl()),
                input.title() == null ? "" : input.title().trim(),
                input.category() == null ? "" : input.category().trim(),
                Urls.optional(input.androidUrl()),
                Urls.optional(input.iosUrl()),
                password,
                input.active() == null || input.active(),
                Boolean.TRUE.equals(input.oneTime()),
                input.expiresAt(),
                input.tags() == null ? Set.of() : input.tags());
    }

    @Transactional(readOnly = true)
    public LinkView get(UUID owner, UUID id) {
        return LinkView.from(owned(owner, id), base);
    }

    public Link owned(UUID owner, UUID id) {
        return links.findById(id)
                .filter(l -> l.getOwnerId().equals(owner))
                .orElseThrow(ApiException::missing);
    }

    @Transactional
    public LinkView update(UUID owner, UUID id, LinkInput input) {
        Link link = links.lockOwned(id, owner).orElseThrow(ApiException::missing);
        if (input.alias() != null && !input.alias().equals(link.getCode()))
            throw ApiException.bad("Alias cannot be changed after creation");
        if (input.algorithm() != null && !input.algorithm().name().equals(link.getAlgorithm()))
            throw ApiException.bad("Algorithm cannot be changed after creation");
        configure(link, input);
        links.flush();
        events.publishEvent(new TrafficHub.Changed(link.getCode()));
        return LinkView.from(link, base);
    }

    @Transactional
    public void delete(UUID owner, UUID id) {
        Link link = links.lockOwned(id, owner).orElseThrow(ApiException::missing);
        links.delete(link);
        links.flush();
        events.publishEvent(new TrafficHub.Changed(link.getCode()));
    }

    @Transactional(readOnly = true)
    public PageView<LinkView> list(
            UUID owner,
            String search,
            String category,
            String tag,
            String status,
            int page,
            int size) {
        if (page < 0 || size < 1 || size > 100 || page > 100000)
            throw ApiException.bad("Use page >= 0 and size 1..100");
        if (!Set.of("all", "active", "expired", "inactive", "consumed").contains(status))
            throw ApiException.bad("Unknown status filter");
        var result =
                links.findAll(
                        (root, query, cb) -> {
                            List<Predicate> p = new ArrayList<>();
                            p.add(cb.equal(root.get("ownerId"), owner));
                            if (search != null && !search.isBlank()) {
                                String escaped =
                                        search.toLowerCase(Locale.ROOT)
                                                .replace("\\", "\\\\")
                                                .replace("%", "\\%")
                                                .replace("_", "\\_");
                                String like = "%" + escaped + "%";
                                p.add(
                                        cb.or(
                                                cb.like(cb.lower(root.get("title")), like, '\\'),
                                                cb.like(
                                                        cb.lower(root.get("targetUrl")),
                                                        like,
                                                        '\\'),
                                                cb.like(cb.lower(root.get("code")), like, '\\')));
                            }
                            if (category != null) p.add(cb.equal(root.get("category"), category));
                            if (tag != null) p.add(cb.isMember(tag, root.get("tags")));
                            Instant now = Instant.now();
                            switch (status) {
                                case "active" -> {
                                    p.add(cb.isTrue(root.get("active")));
                                    p.add(cb.isNull(root.get("consumedAt")));
                                    p.add(
                                            cb.or(
                                                    cb.isNull(root.get("expiresAt")),
                                                    cb.greaterThan(root.get("expiresAt"), now)));
                                }
                                case "expired" ->
                                        p.add(cb.lessThanOrEqualTo(root.get("expiresAt"), now));
                                case "inactive" -> p.add(cb.isFalse(root.get("active")));
                                case "consumed" -> p.add(cb.isNotNull(root.get("consumedAt")));
                                default -> {}
                            }
                            return cb.and(p.toArray(Predicate[]::new));
                        },
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageView<>(
                result.getContent().stream().map(l -> LinkView.from(l, base)).toList(),
                page,
                size,
                result.getTotalElements(),
                result.getTotalPages());
    }
}
