# Deployment preparation verification

Verified on **28 November 2026**. The selected budget is free-only. The source was uploaded with explicit permission to the private repository `Mr-Oggy-bot/linkverse-deployment`. Render sign-in succeeded, but creating PostgreSQL with `plan=free` returned HTTP 402 requiring payment information. No Render resources were created.

The packaged Docker app was subsequently published through a **temporary Cloudflare Quick Tunnel**. Public HTTPS checks passed for database/cache health, CORS, generated public short URLs and one-time browser navigation without premature consumption. Five frontend/API integration checks passed through that public address: assets, authentication, protected link creation/editing/resolution, real benchmarks and dataset separation. The SSE check was explicitly skipped because Quick Tunnels do not support SSE. This public demo requires the computer, Docker and tunnel to stay running; it is not independent cloud hosting. See [PUBLIC_DEMO.md](PUBLIC_DEMO.md).

The table below records the production-container rehearsal, including the full SSE check on the local connection:

| Check | Actual result |
|---|---|
| Backend build and complete suite | 29 passed, 0 failures/errors/skips |
| Render Blueprint against provider JSON schema | Valid |
| Resource plan checks | All three resources explicitly `free` |
| Multi-stage Linux Docker image | Built successfully |
| Production-style container health | Healthy; PostgreSQL and Redis UP |
| Frontend/API integration against the complete container | 6 passed, 0 failed |
| Bundled JS, CSS, image and favicon requests without login | HTTP 200 |
| Browser short-link navigation before resolution | SPA HTTP 200, zero clicks, one-time link unconsumed |
| One-time JSON resolution | First access HTTP 200; subsequent access HTTP 410 |
| Unauthenticated API management request | HTTP 401 |
| Hosted PostgreSQL URI conversion and base URL | Passed fixture checks, including URL-encoded password characters |
| Runtime user | Unprivileged `linkverse` |
| App memory cap | 512 MiB; about 284 MiB observed after integration checks; no OOM termination |

The three new routing unit tests verify that HTML browser GETs are forwarded to the bundled app while API GETs and password POSTs retain their backend behavior. The production integration suite verifies frontend serving, authentication, link creation/search/editing, password resolution, real SSE events, real five-stage benchmarks and dataset separation. Only the suite's generated test links were deleted during cleanup.

The full container is available locally at http://localhost:8088 for this rehearsal. Its PostgreSQL volume and generated test account are isolated from the existing development database. Generated datastore passwords live only in ignored `.runtime/deploy-check.env` and were not printed or included in the source package.

The container build includes the React frontend in the Java 21 JAR; no Node development server is used at runtime. Browser password pages, static assets, the API and Swagger share the deployment's origin. Existing local development on ports 5173/8080 remains supported.

Render free-tier limits still apply to any future publication: cold starts after inactivity, a 30-day lifetime for free PostgreSQL, and disposable cache state. No paid resources, subscriptions, registry publication, GitHub source push or cloud database migration occurred during preparation. See [DEPLOYMENT.md](DEPLOYMENT.md) for the reviewed configuration and remaining account/source requirements.
