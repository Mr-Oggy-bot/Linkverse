# Actual verification report

Verified on 26 November 2026 using Windows PowerShell, Java 21, Maven Wrapper 3.9.11, Spring Boot 3.5.16, PostgreSQL 16 and Redis 7.4 in real Docker containers. Generated application bytecode was independently checked: class-file major version **65 (Java 21)**. Testcontainers databases are isolated from the persistent Compose demonstration database.

## Build and tests

`scripts/test.ps1` executes `mvnw.cmd -B clean verify` with the local Java 21 toolchain. **26 tests, 0 failures, 0 errors, 0 skipped.** An executable Spring Boot JAR is generated at `backend/target/linkverse-1.0.0.jar`.

| Suite | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| BackendIntegrationTest | 12 | 0 | 0 | 0 |
| CacheFallbackTest | 2 | 0 | 0 | 0 |
| StrategyAndValidationTest | 12 | 0 | 0 | 0 |

After the full run, the final SSE disconnect and graceful-shutdown cleanup was verified with one focused integration test: **1 passed, 0 failures, 0 errors** and a successful JAR rebuild, without server errors or forced fork termination. See [sse-regression-results.txt](sse-regression-results.txt). The original full-suite results above remain preserved separately.

Full-suite summaries are preserved in [test-results.txt](test-results.txt). The integration suite makes actual HTTP requests and verifies registration/login/logout, expired sessions, profile updates, ownership for read/edit/delete/QR/analytics, all three generation strategies, custom aliases and simultaneous alias creation, search/category/tag pagination, cache misses/hits/TTL/invalidation and stale revision rejection, passwords, expiration, device targets, activation, deletion, atomic one-time use and rollback, JSON resolution, analytics privacy, real/synthetic separation, idempotent demonstration data, decoded QR contents, OpenAPI/Swagger, allowed/rejected CORS origins, owner-authenticated SSE click delivery, benchmark limits/ownership and Redis outage behavior.

Concurrency checks observed exactly one HTTP 302 and eleven HTTP 410 responses for twelve simultaneous requests to a cached one-time link. With Redis stopped, eight simultaneous one-time requests produced one HTTP 302 and seven HTTP 410 responses. Eight simultaneous creations of the same alias produced one HTTP 201 and seven HTTP 409 responses. A deliberate transaction rollback left both consumption and click count unchanged.

Mockito unit tests check cache failure short-circuiting and local rate enforcement. Strategy/validation tests check Base62 boundary values, 10,000 distinct random codes and 10,000 distinct salted hash codes in the observed sample, HTTP(S) validation and privacy-preserving referral parsing. These sample results do not prove that collisions are impossible.

## Measured benchmark

Actual completed run: `a5f2ef11-dfdd-4b03-affe-4cfddd072aee`, started `2026-11-26T09:21:15.392731Z` and completed `2026-11-26T09:21:16.241400Z`. **100 samples per stage, 4 concurrent workers, ten warmup operations per stage.** Full API output is preserved in [benchmark-results.json](benchmark-results.json).

| Operation | Mean ms | Median ms | P95 ms | Operations/s | Collisions | Cache hits |
|---|---:|---:|---:|---:|---:|---:|
| POSTGRESQL_ONLY | 2.316442 | 2.250300 | 3.475700 | 1587.8 | 0 | 0% |
| REDIS_CACHED | 7.411118 | 5.338550 | 21.884000 | 524.5 | 0 | 100% |
| BASE62_GENERATION | 10.971095 | 4.870750 | 40.843100 | 355.6 | 0 | N/A |
| RANDOM_GENERATION | 0.263551 | 0.040500 | 0.375400 | 9052.9 | 0 | N/A |
| HASH_GENERATION | 0.132434 | 0.043250 | 0.179400 | 16285.3 | 0 | N/A |

The PostgreSQL/Redis stages measure destination retrieval primitives, excluding HTTP, authorization, the PostgreSQL access guard and click persistence. Base62 generation includes real database sequence allocation. Throughput includes concurrent scheduling and batch wall time. Results vary with host load, warmup, network latency and sample size; a warm cache is not guaranteed to win every short local run. Observed zero collisions describes only the sample.

The outage run completed with Redis stopped. Its Redis stage returned **UNAVAILABLE, zero measured samples**, while the database and generator stages returned actual measurements. No fallback timings were labeled as Redis performance. See [redis-outage-benchmark-results.json](redis-outage-benchmark-results.json); placeholder zeros in its unavailable stage are not measurements.

## Execution and demonstration

Compose starts PostgreSQL and Redis with passing health checks; Flyway V1 applies automatically. `scripts/setup.ps1`, `scripts/start.ps1`, `scripts/stop.ps1`, `scripts/test.ps1` and `scripts/seed-demo.ps1` were exercised during development. PowerShell native stderr is treated as diagnostic output and the actual exit code determines success, avoiding false failures on JVM warnings. Containers and database volumes belonging to other projects were retained. Docker's exhausted default pools were handled with a separate configurable LinkVerse subnet, without pruning existing networks.

Demonstration account: `demo@linkverse.local`; its local password is provided in the delivery message and is not stored in this report. Six labeled links and 780 synthetic clicks are persisted in the Compose database. The synthetic dataset is excluded from ordinary real-traffic analytics. Re-running seeding for the same account does not duplicate the dataset.

The final Java 21 demo server was smoke-tested on port 8080: PostgreSQL and Redis both UP, Swagger HTTP 200, a real link redirect HTTP 302, and the second redirect reported Redis HIT. An actual benchmark is persisted in the demo account's history: `6c7c9a49-bab8-48e5-978c-25b7eba18c20`, 200 samples per stage and four workers. Its complete API response is preserved in [demo-benchmark-results.json](demo-benchmark-results.json). The exported frontend contract is [openapi.json](openapi.json).

| Live demo operation | Mean ms | Median ms | P95 ms | Operations/s |
|---|---:|---:|---:|---:|
| PostgreSQL retrieval | 3.529332 | 3.158900 | 5.886000 | 1087.3 |
| Redis retrieval | 7.257378 | 4.844300 | 19.331000 | 541.2 |
| Base62 generation | 4.924661 | 4.360700 | 8.745700 | 785.2 |
| Random generation | 0.440506 | 0.299900 | 1.120100 | 8705.6 |
| Hash generation | 0.182487 | 0.065900 | 0.708300 | 19267.8 |

All five stages measured 200 samples with zero observed collisions; the warmed Redis stage had 100% cache hits. Redis was slower than SQL retrieval in this local run. These are the actual observed values, not an assumed speedup.

## Practical limits

Runtime rechecked on **28 November 2026** after restarting Docker Desktop and the existing LinkVerse services: Java 21 bytecode confirmed, PostgreSQL UP, Redis UP, Swagger HTTP 200, demo login successful, six synthetic links and 780 synthetic clicks retained, and the saved benchmark still COMPLETED. The frontend JSON resolution endpoint remains present in OpenAPI. Application source was unchanged; the earlier full-suite and focused regression results above were retained without rerunning them.

- Real geography is `Unknown` because no trusted geo provider is configured; only labeled synthetic records contain illustrative countries.
- Every redirect checks and locks a PostgreSQL access row, including warm cache hits. This prioritizes restrictions and one-time correctness over a database-free redirect path; hot links serialize at that guard.
- Redis click counters are best effort and expire; PostgreSQL click history is authoritative. During Redis outages, rate limiting is per backend instance. The intended deployment is one backend instance.
- SSE events and recent traces are transient, bounded and process-local. Slow clients can lose live updates; refetch persisted analytics after reconnecting. Open SSE streams end when disconnected or their 30-minute timeout expires.
- Benchmarks share the JVM/database pool with normal traffic, but have a separate coordinator, at most eight workers, bounded samples and deadlines. They are an educational lab rather than a JMH-grade publication benchmark. Interrupting the application can leave an old run marked RUNNING; start a new run after restart.
- No final frontend, email verification/password recovery, destination reputation service, or trusted geography integration is included. The supplied API/OpenAPI contracts support the separately planned frontend.
