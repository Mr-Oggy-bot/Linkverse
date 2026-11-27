# Technical design

## Modules and patterns

One Spring Boot modular monolith. Controllers implement HTTP contracts; services own transactions and access rules; repositories own persistence. DTO records prevent hashes/entities from leaking. Constructor injection makes dependencies explicit. The Strategy interface exposes interchangeable Base62, random and hash implementations. JPA repositories implement the Repository pattern. `ApiException` specializes a runtime exception; composition is preferred for business services.

```mermaid
classDiagram
    class ShorteningStrategy {
      <<interface>>
      algorithm()
      generate(url)
    }
    ShorteningStrategy <|.. Base62Strategy
    ShorteningStrategy <|.. RandomStrategy
    ShorteningStrategy <|.. HashStrategy
    StrategyRegistry o-- ShorteningStrategy
    LinkService --> StrategyRegistry
    LinkService --> LinkRepository
    ResolutionService --> LinkCache
    ResolutionService --> LinkRepository
    ResolutionService --> ClickRepository
    BenchmarkService --> StrategyRegistry
    BenchmarkService --> ExecutorService
```

## Schema

```mermaid
erDiagram
    APP_USERS ||--o{ LINKS : owns
    APP_USERS ||--o{ AUTH_SESSIONS : authenticates
    APP_USERS ||--o{ BENCHMARK_RUNS : executes
    LINKS ||--o{ LINK_TAGS : labels
    LINKS ||--o{ CLICKS : records
```

`app_users`: UUID identity, unique normalized email, BCrypt hash, display name, IANA timezone and creation instant. `auth_sessions`: SHA-256 of a 256-bit random Bearer token, owner and expiry. No plaintext tokens persist. Expired sessions are removed on successful login and never authenticate.

`links`: owner UUID, globally unique immutable code, target/title/category, Android/iOS targets, optional BCrypt link password, active/one-time flags, immutable consumption instant, expiry, algorithm, synthetic label and optimistic revision. Tags use a separate set table. `clicks` stores UTC timestamps, coarse device/browser, referring host, country label, nanosecond duration, cache-hit and synthetic flags. `benchmark_runs` persists status and JSON measurements. Foreign keys cascade link analytics when a link is deleted. Owner/time and link/time indexes support queries. Flyway V1 creates the schema; Hibernate validates it.

## Redirect correctness

1. Rate-limit by a SHA-256 bucket of the direct peer IP; forwarded headers are not trusted.
2. PostgreSQL `SELECT ... FOR UPDATE` reads only access fields and revision. Check active, expiry, consumption and BCrypt link password.
3. Read `lv:destination:{code}`. Accept it only if its revision matches the locked database row. On a miss/outage, load the persistent destination and optionally fill Redis.
4. Select the device-specific target. For a one-time link, set consumption while holding the row lock.
5. Persist the click in the same transaction. A rollback also rolls back consumption. The HTTP 302 is built after the service transaction commits.
6. After commit, invalidate changed entries, increment a Redis counter and publish the owner-scoped event/trace. Redis errors cannot undo a committed click.

All edits/deletions take the same row lock. Stale entries surviving failed invalidation are rejected by revision. A queued concurrent one-time request observes the committed consumption after obtaining the lock. Usage means successfully resolving the link; downstream page load is outside this system's control.

Cache TTL is the smaller of ten minutes and remaining link lifetime (rounded down). Redis click increments are atomic Lua `INCR`/`EXPIRE` operations; counters are best effort over a rolling retention period, never the authoritative analytics total. Metrics are process-local lifetime counters. Redis failures open a short three-second backoff to avoid repeatedly paying timeout costs. Rate limiting uses Redis fixed-minute counters and always-maintained bounded local counters; during outages enforcement is per instance. The intended deployment is a single backend instance.

Creation obtains a parameterized PostgreSQL advisory transaction lock for the candidate code, checks existence, then inserts. The unique database constraint is the final safeguard. Generated collisions retry up to twelve times; occupied aliases return 409. Base62 uses a sequence (gaps are harmless), random uses eight cryptographically random Base62 characters, and hash uses URL plus random salt before SHA-256 and Base62 encoding. Codes are identifiers, not access secrets.

## Authentication and privacy

Stateless HTTP security reads a revocable database-backed Bearer session for each authenticated request. BCrypt strength 10 hashes passwords; UTF-8 passwords are limited to 72 bytes. Bearer headers avoid cookie CSRF. CORS origins are explicit. Errors omit stack traces and SQL/connection details. Owners receive 404 for resources belonging to someone else. Public redirects deliberately reveal only their target after access checks.

Only HTTP/HTTPS absolute destination URLs are accepted; embedded credentials, whitespace and control characters are rejected. The backend never fetches a target, so it does not turn URLs into server-side network requests. Private/local HTTP destinations are permitted for college demonstrations. No raw IP, full user agent or full referring URL is stored. Real geography is `Unknown`: no trusted geo provider or proxy is configured. Untrusted country headers are ignored. Synthetic countries are explicitly labeled. Profile timezone is stored for frontend display; analytics buckets remain UTC.

## Benchmark methodology

One coordinator per backend, no queued runs, at most eight workers, 20–2,000 samples per stage, ten warmups, 15-second stage timeout and a 60-second shared measurement deadline. A maximum of eight worker operations share a 16-connection application pool, leaving capacity for normal requests. This is resource bounding within a monolith, not process-level isolation.

PostgreSQL retrieval executes a real parameterized destination SELECT. Redis retrieval uses a separate warmed `lv:bench:{run}` key with a 120-second TTL; it never modifies the ordinary destination cache. An unavailable Redis stage is explicitly marked `UNAVAILABLE`. Other failures mark the run failed. Three generation strategies execute real code; Base62 includes sequence allocation. Collisions count duplicates among measured generated codes, excluding warmup. Durations use monotonic `System.nanoTime`. Mean/median/nearest-rank P95 describe operation latency; throughput divides completed samples by total concurrent wall time including scheduling. Cache hit ratio is 0 for SQL-only and 1 for a completed warm Redis stage; it is not a fabricated live-traffic statistic.

SSE has at most five connections per owner and 100 total, 20-second heartbeats and a 30-minute lifetime. Delivery uses a bounded queue and may drop live updates under load; persistent click history remains complete. Recent traces retain the last 1,000 process-wide events and return up to 100 belonging to the caller. Benchmark history returns the latest 20 owned runs. These choices keep the university demonstration understandable and bounded.
