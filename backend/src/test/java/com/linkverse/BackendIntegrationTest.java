package com.linkverse;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import com.linkverse.caching.LinkCache;
import com.linkverse.dto.Api.*;
import com.linkverse.repositories.*;
import com.linkverse.services.*;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BackendIntegrationTest {
    static final DockerTestInfrastructure INFRA = new DockerTestInfrastructure();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> INFRA.postgres.getJdbcUrl());
        r.add("spring.datasource.username", () -> INFRA.postgres.getUsername());
        r.add("spring.datasource.password", () -> INFRA.postgres.getPassword());
        r.add("spring.data.redis.host", () -> INFRA.redis.getHost());
        r.add("spring.data.redis.port", () -> INFRA.redis.getMappedPort(6379));
        r.add("app.rate-limit", () -> 10000);
    }

    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired LinkCache cache;
    @Autowired ResolutionService resolver;
    @Autowired LinkRepository links;
    @Autowired ClickRepository clicks;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    final HttpClient client =
            HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
    String token, otherToken;
    UUID owner;

    @BeforeEach
    void accounts() throws Exception {
        var first = register();
        token = first.path("accessToken").asText();
        owner = UUID.fromString(first.path("user").path("id").asText());
        otherToken = register().path("accessToken").asText();
    }

    JsonNode register() throws Exception {
        var response =
                request(
                        "POST",
                        "/api/auth/register",
                        null,
                        Map.of(
                                "email",
                                UUID.randomUUID() + "@example.com",
                                "password",
                                "StudentPass!2026",
                                "displayName",
                                "Student"));
        assertThat(response.statusCode()).isEqualTo(201);
        return data(response);
    }

    HttpResponse<String> request(String method, String path, String bearer, Object body)
            throws Exception {
        return request(method, path, bearer, body, Map.of());
    }

    HttpResponse<String> request(
            String method, String path, String bearer, Object body, Map<String, String> headers)
            throws Exception {
        var builder =
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                        .timeout(Duration.ofSeconds(30));
        if (bearer != null) builder.header("Authorization", "Bearer " + bearer);
        headers.forEach(builder::header);
        builder.method(
                method,
                body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (body != null) builder.header("Content-Type", "application/json");
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    JsonNode data(HttpResponse<String> response) throws Exception {
        return json.readTree(response.body()).path("data");
    }

    JsonNode create(Map<String, Object> options) throws Exception {
        Map<String, Object> input = new HashMap<>(options);
        input.putIfAbsent("targetUrl", "https://example.com/course");
        var response = request("POST", "/api/links", token, input);
        assertThat(response.statusCode()).withFailMessage(response.body()).isEqualTo(201);
        return data(response);
    }

    String code(JsonNode link) {
        return link.path("code").asText();
    }

    String id(JsonNode link) {
        return link.path("id").asText();
    }

    @Test
    @Order(1)
    void registrationLoginProfileLogoutAndValidation() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        Map<String, Object> account =
                Map.of("email", email, "password", "StrongPassword!2026", "displayName", "Student");
        assertThat(request("POST", "/api/auth/register", null, account).statusCode())
                .isEqualTo(201);
        assertThat(request("POST", "/api/auth/register", null, account).statusCode())
                .isEqualTo(409);
        var login = request("POST", "/api/auth/login", null, account);
        assertThat(login.statusCode()).isEqualTo(200);
        String session = data(login).path("accessToken").asText();
        assertThat(
                        request(
                                        "POST",
                                        "/api/auth/login",
                                        null,
                                        Map.of("email", email, "password", "wrong"))
                                .statusCode())
                .isEqualTo(401);
        assertThat(
                        request(
                                        "PUT",
                                        "/api/users/me",
                                        session,
                                        Map.of(
                                                "displayName",
                                                "Updated",
                                                "timezone",
                                                "Asia/Kolkata"))
                                .statusCode())
                .isEqualTo(200);
        assertThat(
                        data(request("GET", "/api/users/me", session, null))
                                .path("displayName")
                                .asText())
                .isEqualTo("Updated");
        assertThat(request("POST", "/api/auth/logout", session, null).statusCode()).isEqualTo(200);
        assertThat(request("GET", "/api/users/me", session, null).statusCode()).isEqualTo(401);
        assertThat(
                        request(
                                        "POST",
                                        "/api/auth/register",
                                        null,
                                        Map.of(
                                                "email",
                                                "bad",
                                                "password",
                                                "short",
                                                "displayName",
                                                ""))
                                .statusCode())
                .isEqualTo(400);
        assertThat(request("GET", "/api/links", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    @Order(2)
    void algorithmsAliasesOwnershipSearchAndDeletion() throws Exception {
        for (String algorithm : List.of("BASE62", "RANDOM", "HASH")) {
            var link = create(Map.of("algorithm", algorithm));
            assertThat(code(link)).matches("[A-Za-z0-9]+");
        }
        var link =
                create(
                        Map.of(
                                "alias",
                                "alias-" + UUID.randomUUID().toString().substring(0, 8),
                                "title",
                                "Course resource",
                                "category",
                                "Study",
                                "tags",
                                List.of("java", "redis")));
        assertThat(
                        request(
                                        "POST",
                                        "/api/links",
                                        token,
                                        Map.of(
                                                "targetUrl",
                                                "https://example.com",
                                                "alias",
                                                code(link)))
                                .statusCode())
                .isEqualTo(409);
        for (String method : List.of("GET", "PUT", "DELETE"))
            assertThat(
                            request(
                                            method,
                                            "/api/links/" + id(link),
                                            otherToken,
                                            method.equals("PUT")
                                                    ? Map.of("targetUrl", "https://evil.example")
                                                    : null)
                                    .statusCode())
                    .isEqualTo(404);
        assertThat(request("GET", "/api/links/" + id(link) + "/qr", otherToken, null).statusCode())
                .isEqualTo(404);
        assertThat(
                        request("GET", "/api/analytics/links/" + id(link), otherToken, null)
                                .statusCode())
                .isEqualTo(404);
        var list =
                data(
                        request(
                                "GET",
                                "/api/links?search=course&tag=java&category=Study&size=2",
                                token,
                                null));
        assertThat(list.path("totalElements").asInt()).isEqualTo(1);
        assertThat(request("DELETE", "/api/links/" + id(link), token, null).statusCode())
                .isEqualTo(200);
        assertThat(request("GET", "/r/" + code(link), null, null).statusCode()).isEqualTo(404);
    }

    @Test
    @Order(2)
    void corsExpiredSessionsAndErrorMetadata() throws Exception {
        var allowed =
                request(
                        "OPTIONS",
                        "/api/links",
                        null,
                        null,
                        Map.of(
                                "Origin",
                                "http://localhost:5173",
                                "Access-Control-Request-Method",
                                "GET"));
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Origin"))
                .contains("http://localhost:5173");
        assertThat(
                        request(
                                        "OPTIONS",
                                        "/api/links",
                                        null,
                                        null,
                                        Map.of(
                                                "Origin",
                                                "https://untrusted.example",
                                                "Access-Control-Request-Method",
                                                "GET"))
                                .statusCode())
                .isEqualTo(403);
        jdbc.update(
                "UPDATE auth_sessions SET expires_at=now()-interval '1 minute' WHERE token_hash=?",
                com.linkverse.utilities.Hashes.sha256(token));
        var denied = request("GET", "/api/users/me", token, null);
        assertThat(denied.statusCode()).isEqualTo(401);
        assertThat(denied.headers().firstValue("X-Request-Id")).isPresent();
        assertThat(json.readTree(denied.body()).path("error").path("code").asText())
                .isEqualTo("UNAUTHENTICATED");
    }

    @Test
    @Order(3)
    void cacheHitInvalidationAndAuthoritativeVersionGuard() throws Exception {
        var link = create(Map.of());
        String path = "/r/" + code(link);
        var first = request("GET", path, null, null);
        assertThat(first.statusCode()).isEqualTo(302);
        assertThat(first.headers().firstValue("X-Cache")).contains("MISS");
        assertThat(request("GET", path, null, null).headers().firstValue("X-Cache"))
                .contains("HIT");
        String old = redis.opsForValue().get("lv:destination:" + code(link));
        assertThat(
                        request(
                                        "PUT",
                                        "/api/links/" + id(link),
                                        token,
                                        Map.of("targetUrl", "https://example.com/updated"))
                                .statusCode())
                .isEqualTo(200);
        assertThat(redis.opsForValue().get("lv:destination:" + code(link))).isNull();
        redis.opsForValue().set("lv:destination:" + code(link), old);
        var updated = request("GET", path, null, null);
        assertThat(updated.statusCode()).isEqualTo(302);
        assertThat(updated.headers().firstValue("Location"))
                .contains("https://example.com/updated");
        assertThat(updated.headers().firstValue("X-Cache")).contains("MISS");
        assertThat(redis.getExpire("lv:destination:" + code(link))).isBetween(1L, 600L);
        assertThat(redis.opsForValue().get("lv:clicks:" + id(link))).isEqualTo("3");
    }

    @Test
    @Order(3)
    void simultaneousAliasesHaveOneWinnerAndTransactionsRollbackConsumption() throws Exception {
        String alias = "race-" + UUID.randomUUID().toString().substring(0, 10);
        List<CompletableFuture<Integer>> pending = new ArrayList<>();
        for (int i = 0; i < 8; i++)
            pending.add(
                    CompletableFuture.supplyAsync(
                            () -> {
                                try {
                                    return request(
                                                    "POST",
                                                    "/api/links",
                                                    token,
                                                    Map.of(
                                                            "targetUrl",
                                                            "https://example.com/race",
                                                            "alias",
                                                            alias))
                                            .statusCode();
                                } catch (Exception e) {
                                    throw new CompletionException(e);
                                }
                            }));
        var statuses = pending.stream().map(CompletableFuture::join).toList();
        assertThat(Collections.frequency(statuses, 201)).isEqualTo(1);
        assertThat(Collections.frequency(statuses, 409)).isEqualTo(7);
        var once = create(Map.of("oneTime", true));
        UUID linkId = UUID.fromString(id(once));
        var transaction =
                new org.springframework.transaction.support.TransactionTemplate(transactions);
        assertThatThrownBy(
                        () ->
                                transaction.executeWithoutResult(
                                        status -> {
                                            resolver.resolve(code(once), null, null, null);
                                            throw new IllegalStateException(
                                                    "Deliberate transaction rollback");
                                        }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(clicks.countByLinkId(linkId)).isZero();
        assertThat(links.findById(linkId).orElseThrow().getConsumedAt()).isNull();
        assertThat(request("GET", "/r/" + code(once), null, null).statusCode()).isEqualTo(302);
    }

    @Test
    @Order(4)
    void expirationProtectionActivationAndDevicesEvenWithCache() throws Exception {
        var link =
                create(
                        Map.of(
                                "password",
                                "secret-link",
                                "androidUrl",
                                "https://example.com/android",
                                "iosUrl",
                                "https://example.com/ios"));
        String path = "/r/" + code(link);
        assertThat(request("GET", path, null, null).statusCode()).isEqualTo(401);
        assertThat(request("POST", path, null, Map.of("password", "wrong")).statusCode())
                .isEqualTo(401);
        var android =
                request(
                        "POST",
                        path,
                        null,
                        Map.of("password", "secret-link"),
                        Map.of("User-Agent", "Android Mobile Chrome/120"));
        assertThat(android.statusCode()).isEqualTo(302);
        assertThat(android.headers().firstValue("Location"))
                .contains("https://example.com/android");
        var ios =
                request(
                        "GET",
                        path,
                        null,
                        null,
                        Map.of(
                                "X-Link-Password",
                                "secret-link",
                                "User-Agent",
                                "iPhone Mobile Safari/17"));
        assertThat(ios.headers().firstValue("Location")).contains("https://example.com/ios");
        assertThat(request("GET", path, null, null).statusCode()).isEqualTo(401);
        request(
                "PUT",
                "/api/links/" + id(link),
                token,
                Map.of("targetUrl", "https://example.com", "active", false));
        assertThat(request("GET", path, null, null).statusCode()).isEqualTo(410);
        request(
                "PUT",
                "/api/links/" + id(link),
                token,
                Map.of(
                        "targetUrl",
                        "https://example.com",
                        "expiresAt",
                        Instant.now().minusSeconds(1).toString()));
        assertThat(request("GET", path, null, null).statusCode()).isEqualTo(410);
        var expiring = create(Map.of("expiresAt", Instant.now().plusSeconds(3).toString()));
        assertThat(request("GET", "/r/" + code(expiring), null, null).statusCode()).isEqualTo(302);
        Thread.sleep(3100);
        assertThat(request("GET", "/r/" + code(expiring), null, null).statusCode()).isEqualTo(410);
        assertThat(
                        request(
                                        "POST",
                                        "/api/links",
                                        token,
                                        Map.of("targetUrl", "javascript:alert(1)"))
                                .statusCode())
                .isEqualTo(400);
    }

    @Test
    @Order(5)
    void concurrentOneTimeLinkCommitsExactlyOneClick() throws Exception {
        var link = create(Map.of("oneTime", true));
        String path = "/r/" + code(link);
        redis.opsForValue()
                .set(
                        "lv:destination:" + code(link),
                        json.writeValueAsString(
                                new LinkCache.Destination(
                                        link.path("version").asLong(),
                                        link.path("targetUrl").asText(),
                                        null,
                                        null)));
        List<CompletableFuture<Integer>> requests = new ArrayList<>();
        for (int i = 0; i < 12; i++)
            requests.add(
                    CompletableFuture.supplyAsync(
                            () -> {
                                try {
                                    return request("GET", path, null, null).statusCode();
                                } catch (Exception e) {
                                    throw new CompletionException(e);
                                }
                            }));
        List<Integer> statuses = requests.stream().map(CompletableFuture::join).toList();
        assertThat(Collections.frequency(statuses, 302)).isEqualTo(1);
        assertThat(Collections.frequency(statuses, 410)).isEqualTo(11);
        assertThat(clicks.countByLinkId(UUID.fromString(id(link)))).isEqualTo(1);
        request(
                "PUT",
                "/api/links/" + id(link),
                token,
                Map.of("targetUrl", "https://example.com/again", "oneTime", false));
        assertThat(request("GET", path, null, null).statusCode()).isEqualTo(410);
    }

    @Test
    @Order(5)
    void swaggerJsonResolutionSupportsPasswordFormsAndOneTimeLinks() throws Exception {
        var link = create(Map.of("password", "json-password", "oneTime", true));
        String path = "/api/public/links/" + code(link) + "/resolve";
        assertThat(request("POST", path, null, null).statusCode()).isEqualTo(401);
        var response = request("POST", path, null, Map.of("password", "json-password"));
        assertThat(response.statusCode()).isEqualTo(200);
        var resolved = data(response);
        assertThat(resolved.path("destination").asText()).isEqualTo("https://example.com/course");
        assertThat(resolved.path("stages").isArray()).isTrue();
        assertThat(
                        request(
                                        "GET",
                                        "/r/" + code(link),
                                        null,
                                        null,
                                        Map.of("X-Link-Password", "json-password"))
                                .statusCode())
                .isEqualTo(410);
        assertThat(clicks.countByLinkId(UUID.fromString(id(link)))).isEqualTo(1);
    }

    @Test
    @Order(6)
    void analyticsPrivacySyntheticDataQrAndSwagger() throws Exception {
        var link = create(Map.of());
        request(
                "GET",
                "/r/" + code(link),
                null,
                null,
                Map.of(
                        "Referer",
                        "https://referral.example/private?secret=yes",
                        "User-Agent",
                        "Mozilla Chrome/120",
                        "X-Country",
                        "IN"));
        var analytics = data(request("GET", "/api/analytics/dashboard", token, null));
        assertThat(analytics.path("totalClicks").asInt()).isEqualTo(1);
        assertThat(analytics.path("geography").get(0).path("label").asText()).isEqualTo("Unknown");
        assertThat(analytics.path("referrers").get(0).path("label").asText())
                .isEqualTo("referral.example");
        assertThat(request("POST", "/api/demo/seed", token, null).statusCode()).isEqualTo(200);
        assertThat(
                        data(request(
                                        "GET",
                                        "/api/analytics/dashboard?dataset=synthetic",
                                        token,
                                        null))
                                .path("totalClicks")
                                .asInt())
                .isEqualTo(780);
        assertThat(
                        data(request("GET", "/api/analytics/dashboard?dataset=real", token, null))
                                .path("totalClicks")
                                .asInt())
                .isEqualTo(1);
        assertThat(data(request("POST", "/api/demo/seed", token, null)).path("clicks").asInt())
                .isEqualTo(780);
        assertThat(request("GET", "/api/cache/traces", token, null).body())
                .contains("Redis")
                .doesNotContain("secret=yes");
        var qr =
                client.send(
                        HttpRequest.newBuilder(
                                        URI.create(
                                                "http://127.0.0.1:"
                                                        + port
                                                        + "/api/links/"
                                                        + id(link)
                                                        + "/qr"))
                                .header("Authorization", "Bearer " + token)
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofByteArray());
        assertThat(qr.statusCode()).isEqualTo(200);
        assertThat(qr.body()).startsWith((byte) 137, (byte) 80, (byte) 78, (byte) 71);
        var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(qr.body()));
        var bitmap =
                new com.google.zxing.BinaryBitmap(
                        new com.google.zxing.common.HybridBinarizer(
                                new com.google.zxing.client.j2se.BufferedImageLuminanceSource(
                                        image)));
        assertThat(new com.google.zxing.MultiFormatReader().decode(bitmap).getText())
                .isEqualTo(link.path("shortUrl").asText());
        var openapi = request("GET", "/v3/api-docs", null, null);
        assertThat(openapi.statusCode()).withFailMessage(openapi.body()).isEqualTo(200);
        assertThat(openapi.body()).contains("/api/benchmarks", "/api/analytics/live", "/r/{code}");
        assertThat(request("GET", "/swagger-ui/index.html", null, null).statusCode())
                .isEqualTo(200);
    }

    @Test
    @Order(7)
    void liveStreamPublishesOwnerClick() throws Exception {
        var link = create(Map.of());
        var stream =
                client.send(
                        HttpRequest.newBuilder(
                                        URI.create(
                                                "http://127.0.0.1:" + port + "/api/analytics/live"))
                                .header("Authorization", "Bearer " + token)
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofInputStream());
        assertThat(stream.statusCode()).isEqualTo(200);
        try (var input = stream.body();
                var reader = new java.io.BufferedReader(new java.io.InputStreamReader(input))) {
            var received =
                    CompletableFuture.supplyAsync(
                            () -> {
                                try {
                                    StringBuilder content = new StringBuilder();
                                    String line;
                                    while ((line = reader.readLine()) != null) {
                                        content.append(line);
                                        if (content.toString().contains(code(link)))
                                            return content.toString();
                                    }
                                    return content.toString();
                                } catch (Exception e) {
                                    throw new CompletionException(e);
                                }
                            });
            request("GET", "/r/" + code(link), null, null);
            assertThat(received.get(10, TimeUnit.SECONDS)).contains("event:click", code(link));
        }
    }

    @Test
    @Order(8)
    void realBoundedBenchmarksAndOwnership() throws Exception {
        var link = create(Map.of());
        var response =
                request(
                        "POST",
                        "/api/benchmarks",
                        token,
                        Map.of("linkId", id(link), "iterations", 100, "concurrency", 4));
        assertThat(response.statusCode()).isEqualTo(202);
        String runId = data(response).path("id").asText();
        JsonNode run = null;
        for (int i = 0; i < 150; i++) {
            run = data(request("GET", "/api/benchmarks/" + runId, token, null));
            if (Set.of("COMPLETED", "FAILED").contains(run.path("status").asText())) break;
            Thread.sleep(200);
        }
        assertThat(run.path("status").asText())
                .withFailMessage(run.toPrettyString())
                .isEqualTo("COMPLETED");
        var measurements = run.path("results").path("measurements");
        assertThat(measurements.size()).isEqualTo(5);
        for (JsonNode m : measurements) {
            assertThat(m.path("status").asText()).isEqualTo("MEASURED");
            assertThat(m.path("samples").asInt()).isEqualTo(100);
            assertThat(m.path("meanMs").asDouble()).isPositive();
            assertThat(m.path("throughputPerSecond").asDouble()).isPositive();
        }
        Files.createDirectories(Path.of("target/verification"));
        Files.writeString(Path.of("target/verification/benchmark.json"), run.toPrettyString());
        assertThat(request("GET", "/api/benchmarks/" + runId, otherToken, null).statusCode())
                .isEqualTo(404);
        assertThat(
                        request(
                                        "POST",
                                        "/api/benchmarks",
                                        token,
                                        Map.of(
                                                "linkId",
                                                id(link),
                                                "iterations",
                                                999999,
                                                "concurrency",
                                                50))
                                .statusCode())
                .isEqualTo(400);
    }

    @Test
    @Order(9)
    void redisOutageFallsBackAndStillEnforcesOneTimeExpiryAndPasswords() throws Exception {
        var normal = create(Map.of());
        var once = create(Map.of("oneTime", true));
        var protectedLink = create(Map.of("password", "link-secret"));
        var expired = create(Map.of("expiresAt", Instant.now().minusSeconds(10).toString()));
        request("GET", "/r/" + code(normal), null, null);
        request(
                "GET",
                "/r/" + code(protectedLink),
                null,
                null,
                Map.of("X-Link-Password", "link-secret"));
        INFRA.stopRedis();
        try {
            var fallback = request("GET", "/r/" + code(normal), null, null);
            assertThat(fallback.statusCode()).isEqualTo(302);
            assertThat(fallback.headers().firstValue("X-Cache")).contains("MISS");
            assertThat(request("GET", "/r/" + code(protectedLink), null, null).statusCode())
                    .isEqualTo(401);
            assertThat(
                            request(
                                            "GET",
                                            "/r/" + code(protectedLink),
                                            null,
                                            null,
                                            Map.of("X-Link-Password", "link-secret"))
                                    .statusCode())
                    .isEqualTo(302);
            assertThat(request("GET", "/r/" + code(expired), null, null).statusCode())
                    .isEqualTo(410);
            List<CompletableFuture<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 8; i++)
                futures.add(
                        CompletableFuture.supplyAsync(
                                () -> {
                                    try {
                                        return request("GET", "/r/" + code(once), null, null)
                                                .statusCode();
                                    } catch (Exception e) {
                                        throw new CompletionException(e);
                                    }
                                }));
            var statuses = futures.stream().map(CompletableFuture::join).toList();
            assertThat(Collections.frequency(statuses, 302)).isEqualTo(1);
            assertThat(Collections.frequency(statuses, 410)).isEqualTo(7);
            assertThat(cache.stats().available()).isFalse();
            request(
                    "PUT",
                    "/api/links/" + id(normal),
                    token,
                    Map.of("targetUrl", "https://example.com", "active", false));
            assertThat(request("GET", "/r/" + code(normal), null, null).statusCode())
                    .isEqualTo(410);
            var runResponse =
                    request(
                            "POST",
                            "/api/benchmarks",
                            token,
                            Map.of("linkId", id(normal), "iterations", 20, "concurrency", 2));
            assertThat(runResponse.statusCode()).isEqualTo(202);
            String runId = data(runResponse).path("id").asText();
            JsonNode run = null;
            for (int i = 0; i < 150; i++) {
                run = data(request("GET", "/api/benchmarks/" + runId, token, null));
                if (Set.of("COMPLETED", "FAILED").contains(run.path("status").asText())) break;
                Thread.sleep(100);
            }
            assertThat(run.path("status").asText()).isEqualTo("COMPLETED");
            assertThat(run.path("results").path("measurements").get(1).path("status").asText())
                    .isEqualTo("UNAVAILABLE");
            assertThat(run.path("results").path("measurements").get(1).path("samples").asInt())
                    .isZero();
            Files.createDirectories(Path.of("target/verification"));
            Files.writeString(
                    Path.of("target/verification/redis-outage-benchmark.json"),
                    run.toPrettyString());
        } finally {
            INFRA.startRedis();
        }
    }

    @AfterAll
    static void close() {
        INFRA.close();
    }
}
