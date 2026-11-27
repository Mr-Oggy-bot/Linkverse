package com.linkverse.benchmarking;

import com.fasterxml.jackson.databind.*;
import com.linkverse.dto.Api.BenchmarkInput;
import com.linkverse.entities.BenchmarkRun;
import com.linkverse.exceptions.ApiException;
import com.linkverse.repositories.*;
import com.linkverse.services.LinkService;
import com.linkverse.strategies.*;

import jakarta.annotation.PreDestroy;

import org.slf4j.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

@Service
public class BenchmarkService {
    public record Measurement(
            String name,
            String status,
            int samples,
            double meanMs,
            double medianMs,
            double p95Ms,
            double throughputPerSecond,
            long collisions,
            Double cacheHitRatio,
            String note) {
        @com.fasterxml.jackson.annotation.JsonProperty("collisionFrequency")
        public double collisionFrequency() {
            return samples == 0 ? 0 : (double) collisions / samples;
        }
    }

    public record RunView(
            UUID id,
            String status,
            Instant createdAt,
            Instant completedAt,
            JsonNode results,
            String error) {}

    private static final Logger log = LoggerFactory.getLogger(BenchmarkService.class);
    private final BenchmarkRepository runs;
    private final LinkService links;
    private final StrategyRegistry strategies;
    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final ThreadPoolExecutor coordinator =
            new ThreadPoolExecutor(
                    1,
                    1,
                    0,
                    TimeUnit.SECONDS,
                    new SynchronousQueue<>(),
                    r -> {
                        Thread t = new Thread(r, "benchmark-coordinator");
                        t.setDaemon(true);
                        return t;
                    },
                    new ThreadPoolExecutor.AbortPolicy());

    public BenchmarkService(
            BenchmarkRepository runs,
            LinkService links,
            StrategyRegistry strategies,
            JdbcTemplate jdbc,
            StringRedisTemplate redis,
            ObjectMapper json) {
        this.runs = runs;
        this.links = links;
        this.strategies = strategies;
        this.jdbc = jdbc;
        this.redis = redis;
        this.json = json;
    }

    public RunView start(UUID owner, BenchmarkInput input) {
        var link = links.get(owner, input.linkId());
        BenchmarkRun run = runs.save(new BenchmarkRun(owner));
        try {
            coordinator.execute(() -> execute(run.getId(), owner, input, link.targetUrl()));
        } catch (RejectedExecutionException e) {
            runs.deleteById(run.getId());
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "BENCHMARK_BUSY",
                    "One benchmark is already running; retry later");
        }
        return view(run);
    }

    private void execute(UUID id, UUID owner, BenchmarkInput input, String target) {
        BenchmarkRun run = runs.findById(id).orElseThrow();
        run.running();
        runs.save(run);
        String key = "lv:bench:" + id;
        ExecutorService workers = Executors.newFixedThreadPool(input.concurrency());
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            List<Measurement> measured = new ArrayList<>();
            Supplier<String> database =
                    () ->
                            jdbc.queryForObject(
                                    "SELECT target_url FROM links WHERE id=? AND owner_id=?",
                                    String.class,
                                    input.linkId(),
                                    owner);
            measured.add(
                    measure(
                            "POSTGRESQL_ONLY",
                            input,
                            workers,
                            database,
                            false,
                            0.0,
                            deadline,
                            "Destination SELECT only; pooled connection; excludes HTTP and access guard"));
            try {
                redis.opsForValue().set(key, target, Duration.ofSeconds(120));
                measured.add(
                        measure(
                                "REDIS_CACHED",
                                input,
                                workers,
                                () -> {
                                    String value = redis.opsForValue().get(key);
                                    if (value == null)
                                        throw new IllegalStateException("Benchmark cache miss");
                                    return value;
                                },
                                false,
                                1.0,
                                deadline,
                                "Warm isolated benchmark key; excludes HTTP and PostgreSQL access guard"));
            } catch (Exception e) {
                measured.add(
                        new Measurement(
                                "REDIS_CACHED",
                                "UNAVAILABLE",
                                0,
                                0,
                                0,
                                0,
                                0,
                                0,
                                null,
                                "Redis unavailable; no fallback measurements substituted"));
            }
            for (Algorithm algorithm : Algorithm.values())
                measured.add(
                        measure(
                                algorithm.name() + "_GENERATION",
                                input,
                                workers,
                                () -> strategies.get(algorithm).generate(target),
                                true,
                                null,
                                deadline,
                                algorithm == Algorithm.BASE62
                                        ? "Includes PostgreSQL sequence allocation; collisions within measured sample"
                                        : "Collisions within measured sample"));
            run.complete(
                    json.writeValueAsString(
                            Map.of(
                                    "measurements",
                                    measured,
                                    "iterations",
                                    input.iterations(),
                                    "concurrency",
                                    input.concurrency(),
                                    "synthetic",
                                    false,
                                    "warmupOperationsPerStage",
                                    10,
                                    "environment",
                                    "Local JVM; microbenchmark with scheduler/network/database noise; compare repeated runs")));
        } catch (Exception e) {
            log.warn("Benchmark {} failed", id, e);
            run.fail();
        } finally {
            workers.shutdownNow();
            try {
                redis.delete(key);
            } catch (Exception ignored) {
            }
            runs.save(run);
        }
    }

    private Measurement measure(
            String name,
            BenchmarkInput input,
            ExecutorService workers,
            Supplier<String> operation,
            boolean collisions,
            Double hitRatio,
            long deadline,
            String note)
            throws Exception {
        for (int i = 0; i < 10; i++) {
            if (System.nanoTime() > deadline) throw new TimeoutException();
            operation.get();
        }
        Set<String> seen = ConcurrentHashMap.newKeySet();
        java.util.concurrent.atomic.LongAdder duplicate =
                new java.util.concurrent.atomic.LongAdder();
        List<Callable<Long>> tasks = new ArrayList<>();
        for (int i = 0; i < input.iterations(); i++)
            tasks.add(
                    () -> {
                        long start = System.nanoTime();
                        String value = operation.get();
                        long elapsed = System.nanoTime() - start;
                        if (collisions && !seen.add(value)) duplicate.increment();
                        return elapsed;
                    });
        long start = System.nanoTime();
        long remaining = deadline - start;
        if (remaining <= 0) throw new TimeoutException();
        List<Future<Long>> futures =
                workers.invokeAll(
                        tasks,
                        Math.min(remaining, TimeUnit.SECONDS.toNanos(15)),
                        TimeUnit.NANOSECONDS);
        long elapsed = System.nanoTime() - start;
        long[] times = new long[futures.size()];
        for (int i = 0; i < futures.size(); i++) times[i] = futures.get(i).get();
        Arrays.sort(times);
        int n = times.length;
        double mean = Arrays.stream(times).average().orElse(0) / 1e6;
        double median =
                (n % 2 == 0 ? (times[n / 2 - 1] / 2.0 + times[n / 2] / 2.0) : times[n / 2]) / 1e6;
        return new Measurement(
                name,
                "MEASURED",
                n,
                mean,
                median,
                times[(int) Math.ceil(n * .95) - 1] / 1e6,
                n / (elapsed / 1e9),
                duplicate.sum(),
                hitRatio,
                note);
    }

    public RunView get(UUID owner, UUID id) {
        return view(runs.findByIdAndOwnerId(id, owner).orElseThrow(ApiException::missing));
    }

    public List<RunView> list(UUID owner) {
        return runs.findTop20ByOwnerIdOrderByCreatedAtDesc(owner).stream().map(this::view).toList();
    }

    private RunView view(BenchmarkRun run) {
        try {
            return new RunView(
                    run.getId(),
                    run.getStatus(),
                    run.getCreatedAt(),
                    run.getCompletedAt(),
                    run.getResultJson() == null ? null : json.readTree(run.getResultJson()),
                    run.getError());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @PreDestroy
    public void close() {
        coordinator.shutdownNow();
    }
}
