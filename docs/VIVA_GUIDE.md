# Viva guide

**Why a modular monolith?** One application is easier to run, test and explain. Packages separate HTTP, business rules, persistence, cache, analytics and benchmarks without deploying microservices.

**Where is encapsulation?** JPA entity fields are private. Business methods such as `consume` and `configure` control changes. Immutable DTO records expose safe values instead of mutable entities or hashes.

**Where are abstraction and polymorphism?** `ShorteningStrategy` abstracts generation. Spring injects its Base62, random and hash implementations. `StrategyRegistry` selects an implementation at runtime; `LinkService` calls the interface without knowing its concrete class.

**Where is inheritance useful?** `ApiException` extends RuntimeException, `SessionFilter` extends OncePerRequestFilter, and repository interfaces extend Spring Data abstractions. Business services favor composition rather than artificial class hierarchies.

**Which collections and generics are used?** EnumMap stores strategy mappings; HashSet prevents duplicate tags/codes; concurrent maps/deques hold rate buckets, subscribers and traces; List holds results. `Envelope<T>` and `PageView<T>` provide type-safe reusable contracts. Streams/lambdas map entities, aggregate samples and manage subscriptions.

**Explain Base62.** Repeatedly take remainder modulo 62 and divide by 62, then reverse the digits. Sequence 62 becomes `10`. PostgreSQL provides globally distinct sequence values, including under concurrency. Sequence gaps after rollbacks are acceptable.

**Are random/hash codes collision-free?** No. Random uses 62^8 possible eight-character codes. The salted hash maps a SHA-256 prefix to Base62. Database uniqueness, advisory candidate locks and bounded retry logic handle collisions. Benchmark collision counts only describe the observed sample.

**Why Redis?** It avoids reading destination payloads/tags repeatedly, provides TTL eviction, atomic counters and distributed rate buckets. PostgreSQL is durable truth. The cache has a database revision check and a short outage backoff.

**Why still query PostgreSQL on a cache hit?** Cached flags can become stale. A lightweight locked access projection guarantees current activation/password/expiry and exactly one successful one-time consumption. Strong correctness costs a database round trip; isolated Redis retrieval benchmarks must not be advertised as end-to-end redirect speedups.

**How does one-time concurrency work?** PostgreSQL row locks serialize requests for a code. The winner checks access, marks consumption and inserts the click in one transaction. Later requests see consumption and return 410. Redis is not the lock or source of truth.

**What is a transaction?** A set of operations committed atomically or rolled back. Here link consumption and click persistence succeed together. After-commit listeners handle best-effort Redis/SSE work only after persistence succeeds.

**What happens on a Redis outage?** Cache operations fail open to PostgreSQL. Access checks and click persistence still work. Rate limiting falls back to bounded local fixed-minute counters. Global Redis counters may miss increments; database totals remain accurate.

**How are passwords and tokens protected?** BCrypt is a slow salted password hash. A session token contains 256 random bits; only its SHA-256 digest is stored. Logout deletes the session row. Protected-link passwords are also BCrypt hashes and never appear in URL parameters.

**How is ownership enforced?** Every management resource query checks owner UUID from the authenticated security context. IDs in a request body cannot override ownership. Other owners receive 404. Public redirects apply link access restrictions rather than owner authentication.

**How do threads improve the benchmark?** A dedicated coordinator owns one run and a fixed ExecutorService executes bounded batches with up to eight workers. Futures collect actual durations; deadlines cancel incomplete batches. Normal HTTP requests use separate threads, though all share finite JVM/database resources.

**Mean, median, P95 and throughput?** Mean is arithmetic average. Median is the middle sorted latency (average of two middle samples for even counts). Nearest-rank P95 is the latency at ceiling(0.95*N). Throughput is completed operations divided by concurrent batch wall time. Monotonic nanoTime measures durations without clock adjustments.

**Why is this not JMH?** The lab intentionally demonstrates real database/network retrieval plus concurrency in an understandable university application. Warmups and limits reduce obvious noise, but JVM scheduling, background processes and connection pools affect results. Compare repeated local runs and state the methodology.

**What is SSE?** One long-lived HTTP response streams named server events. It fits one-way traffic updates. Heartbeats keep the stream active; authorization scopes events to the owner. It is not durable messaging, so the frontend refetches database totals after reconnecting.

**How is analytics privacy-conscious?** Only coarse parsed device/browser and referring host are retained. Raw IPs/full user agents/full referring URLs are not stored. Real country remains Unknown without a legitimate provider. Synthetic records have an explicit flag and are excluded by default.

**How are database changes managed?** Flyway applies ordered versioned SQL exactly once. Hibernate validates mappings rather than generating an uncontrolled schema. Foreign keys and unique constraints enforce relationships and alias safety.

**What are the main limitations?** Single-instance college scope; each redirect locks a PostgreSQL row; live events can be dropped under load; no destination reputation service or configured geography provider; benchmark results are environment-specific; Redis counters are best effort; no final frontend yet.
