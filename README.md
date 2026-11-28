# LinkVerse

A Java 21 URL-shortening and link-management project with a connected React/TypeScript frontend, Redis experiments and real performance comparisons. The frontend follows the supplied editorial design reference with ivory surfaces, sculptural link artwork, coral charts and a navy/lime performance lab.

## Start on Windows

Requirements: JDK 21 (`JAVA_HOME`), PowerShell, internet on the first Maven run and a running Docker Desktop. The checked-in Maven Wrapper downloads Maven 3.9.11 automatically.

The frontend additionally requires Node.js 22.12 or newer. Start it in a second terminal after the backend:

```powershell
cd LinkVerse
.\scripts\start-frontend.ps1
```

Open **http://localhost:5173**. See [frontend setup and workflows](frontend/README.md). The guest view is a labeled synthetic preview; sign in to create/manage persistent links and stream actual traffic. Frontend share links and QR codes use `/r/{code}` on the frontend origin, which supports password forms before destination resolution.

```powershell
cd LinkVerse
.\scripts\setup.ps1
.\scripts\start.ps1
```

This creates PostgreSQL 16 and Redis 7.4 containers, runs Flyway and starts the backend in the foreground. Tests use separate disposable Testcontainers services and never touch the development database. Stop the backend with Ctrl+C, then `scripts/stop.ps1`. Database volumes are retained. Local Compose credentials are demonstration defaults, configurable in `.env`; no external account is required. Scripts detect the standard per-user Docker Desktop installation when it is absent from PATH.

Ports 5432, 6379 and 8080 must be available. Scripts prefer the downloaded Java 21 toolchain under the sibling `.tools` directory when present, otherwise they use `JAVA_HOME`. Compose uses an explicit private subnet to work on machines whose default Docker address pools are full; change `LINKVERSE_SUBNET` in `.env` if that subnet overlaps your network.

- Swagger: http://localhost:8080/swagger-ui/index.html
- Frontend: http://localhost:5173
- OpenAPI: http://localhost:8080/v3/api-docs
- API: http://localhost:8080/api
- Redirect: http://localhost:8080/r/{code}
- Health: http://localhost:8080/api/health

Seed a local account and synthetic analytics:

```powershell
.\scripts\seed-demo.ps1
```

The script prints the generated local password. Save it or supply `-Email` and `-Password` explicitly for later logins. For an existing account, pass its saved password explicitly: `scripts/seed-demo.ps1 -Password '<saved-local-password>'`. Seeding adds six labeled links and 780 synthetic click records. Real analytics are the default; choose `dataset=synthetic` to view demonstration visualizations.

## Features

- Revocable opaque Bearer sessions, BCrypt passwords, registration/login/logout and profile/timezone settings.
- Base62/PostgreSQL sequence, SecureRandom and salted SHA-256 strategies; aliases and database-enforced collision safety.
- Ownership-protected CRUD, search, categories, tags, pagination, expiration, deactivation, link passwords, one-time access, Android/iOS destinations and QR PNGs.
- Redis cache-aside destination lookup, TTLs, revision checks, invalidation, atomic click counters, rate limits and outage fallback.
- PostgreSQL click history, daily traffic, popular links, device/browser/referral/geographic distributions, latency and cache ratios. No raw IP addresses or full user agents/referrer URLs are persisted.
- Authenticated SSE click events, heartbeats and per-owner recent resolution traces.
- Bounded concurrent benchmarks with real mean/median/P95, throughput, collisions and cache ratios; asynchronous run/poll APIs.
- Responsive editorial frontend: overview, searchable link library, insights, benchmark controls/history, live traffic, account preferences, QR downloads and public password-link pages.

## Deployment

The complete frontend and API can run from one Java 21 production container using the root `Dockerfile`. `render.yaml` defines a free-only web service, PostgreSQL and cache. See [deployment setup](docs/DEPLOYMENT.md) and [actual deployment checks](docs/DEPLOYMENT_TEST_REPORT.md). A signed-in hosting account and explicit authorization for any source upload are required before publication. No cloud deployment or GitHub push is performed automatically by the local scripts.

A temporary public demo can also run through Docker and Cloudflare Quick Tunnel with no billing account. See [public demo start/stop instructions](docs/PUBLIC_DEMO.md). This requires the host computer to remain awake and online; the address changes when the tunnel restarts, and live SSE is unavailable through Quick Tunnels. On 28 November 2026, the public HTTPS frontend/API passed five integration checks, with the unsupported SSE check explicitly skipped. Render provisioning was blocked by its payment-verification requirement even with the free database plan selected.

## Architecture

```mermaid
flowchart LR
    U[React frontend / Swagger] --> API[Spring Boot API]
    API --> S[Secure Bearer sessions]
    API --> G[PostgreSQL access guard]
    G --> R{Redis destination cache}
    R -->|miss or outage| P[(PostgreSQL destination)]
    P --> R
    R --> C[PostgreSQL click transaction]
    C --> H[HTTP 302]
    C --> E[After commit: counters / SSE / traces]
    API --> B[Bounded benchmark executor]
```

PostgreSQL remains authoritative, including on warm cache hits. A lightweight locked row projection verifies access and revision before reading a cached destination. This intentionally trades a fully database-free redirect for dependable edits and one-time semantics. Benchmarks compare isolated retrieval operations; they do not imply that an entire redirect avoids PostgreSQL.

## Test and build

```powershell
.\scripts\test.ps1
cd backend
.\mvnw.cmd -B verify
java -jar target/linkverse-1.0.0.jar
```

Backend tests automatically start real temporary PostgreSQL 16 and Redis 7.4 containers on random ports. A running Docker daemon is required; no pre-existing database is needed. See [backend verification](docs/TEST_REPORT.md) and [frontend verification](docs/FRONTEND_TEST_REPORT.md). Frontend checks use `npm.cmd run build` and `npm.cmd test` from `frontend/`; its optional integration suite uses a running local backend/frontend and an existing test account supplied through environment variables.

Configuration is in `backend/src/main/resources/application.yml` and `.env.example`. Scripts import `.env`; direct `java -jar` requires environment variables to be exported separately. Set `BASE_URL` to the backend's reachable origin before generating QR codes. CORS permits only configured frontend origins. Session tokens belong in the Authorization header, including SSE fetch requests.

See [API guide](docs/API_GUIDE.md), the [exported OpenAPI contract](docs/openapi.json), [technical design](docs/TECHNICAL_DESIGN.md) and [viva guide](docs/VIVA_GUIDE.md). Dependency versions are pinned in `backend/pom.xml`; Spring Boot manages transitive versions. No GitHub push is performed.
