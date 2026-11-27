# Frontend integration

Base URL: `http://localhost:8080/api`. Interactive contract: `/swagger-ui/index.html`; machine-readable contract: `/v3/api-docs`, also exported as [openapi.json](openapi.json) for frontend integration. Dates are ISO-8601 UTC instants. Management responses use `{ "data": ..., "meta": { "timestamp": "..." } }`. Errors use `{ "error": { "code": "...", "message": "...", "details": [] }, "timestamp": "...", "path": "..." }`. All responses have `X-Request-Id` and `Cache-Control: no-store`.

## Authentication

```http
POST /api/auth/register
Content-Type: application/json

{"email":"student@example.com","password":"LocalDemo!2026","displayName":"Student"}
```

```json
{"data":{"accessToken":"opaque-token","tokenType":"Bearer","expiresAt":"2026-11-25T10:00:00Z","user":{"id":"a UUID","email":"student@example.com","displayName":"Student","timezone":"UTC","createdAt":"2026-11-24T10:00:00Z"}},"meta":{"timestamp":"2026-11-24T10:00:00Z"}}
```

These response values are illustrative, not credentials or benchmark results. `POST /auth/login` accepts email/password and returns the same shape. Set `Authorization: Bearer <accessToken>` on every authenticated request. Paste only the token into Swagger's Authorize dialog. `POST /auth/logout` revokes the current token. Sessions expire after 24 hours. `GET /users/me` reads the profile; `PUT /users/me` accepts `{"displayName":"Student","timezone":"Asia/Kolkata"}`. Store tokens in memory where practical; never place tokens or passwords in URL query strings.

## Links

```http
POST /api/links
Authorization: Bearer <token>
Content-Type: application/json

{"targetUrl":"https://example.com/course","title":"Java course","category":"Study","alias":"java-course","algorithm":"BASE62","androidUrl":"https://example.com/android","iosUrl":null,"password":null,"active":true,"oneTime":false,"expiresAt":null,"tags":["java","semester-3"]}
```

The 201 response includes UUID `id`, `code`, `shortUrl`, destination fields, booleans, timestamps, tags and revision. Password hashes are never returned; use `passwordProtected`. Omit alias to generate a code. Algorithm values are `BASE62`, `RANDOM`, `HASH`; the default is `BASE62`. Aliases are 3–40 ASCII letters/digits/underscore/hyphen. Duplicate aliases return 409.

| Method/path | Purpose |
|---|---|
| `GET /links?search=java&category=Study&tag=java&status=active&page=0&size=20` | Search/filter with `items`, `totalElements`, `totalPages`; max size 100 |
| `GET /links/{id}` | Read owned link |
| `PUT /links/{id}` | Replace all mutable fields using the creation body |
| `DELETE /links/{id}` | Delete owned link and its click history |
| `GET /links/{id}/qr` | Binary `image/png` QR for its short URL |

Status values: `all`, `active`, `expired`, `inactive`, `consumed`. PUT defaults missing active to true, missing oneTime to false, missing tags to empty, missing title/category to empty, and null/missing password to no protection. Alias and algorithm cannot change; omit them on PUT. Consumption is never reset, even if oneTime becomes false. Expired creation is allowed for demonstrations.

The backend's `GET /r/{code}` is public and returns 302 with `Location`, `X-Cache: HIT|MISS` and `Server-Timing`. Password-protected links accept `X-Link-Password: ...` or `POST /r/{code}` with `{"password":"..."}`. Missing/wrong password returns 401 (`LINK_PASSWORD_REQUIRED`); expired, inactive and consumed links return 410. Direct navigation to a protected backend link returns a JSON password error. The frontend supplies its own `/r/{code}` route on port 5173, with a password form and JSON resolution; copied frontend links and its QR downloads use that route. Use backend headers or traces to inspect direct backend redirects; Swagger/browser fetch may automatically follow a 302 and be subject to the destination's CORS policy. `curl.exe -i` shows the original 302 without following it.

For Swagger and frontend password forms, use public `POST /api/public/links/{code}/resolve` with no body for ordinary links or `{"password":"..."}` for protected links. It returns the usual JSON envelope with `destination`, `code`, `cacheHit`, `stages` and `serverLatencyNanos`. This performs a real resolution, records a click and consumes a one-time link. Navigate directly to the returned destination with `window.location.assign(data.destination)`; requesting the short URL again would count another access or reject an already consumed link.

Android/iOS user agents choose their configured targets; other devices use targetUrl. Do not cache the redirect in the frontend. One-time access is consumed when resolution commits, including requests made through API testing tools.

## Analytics and live events

`GET /analytics/dashboard?dataset=real` returns owner totals, daily UTC timeline, popular links, device/browser/referrer/geographic distributions, actual cache-hit ratio and average server resolution latency. `dataset=synthetic` selects labeled demonstration records; `all` combines them explicitly. `GET /analytics/links/{id}` scopes click aggregations to an owned link; the dashboard's link counts and popular list are owner-wide context. `country=Unknown` is expected for real traffic until a trustworthy geo integration is configured. Synthetic geographic labels identify themselves. Resolution latency excludes network transit, click insertion/commit and after-commit listeners.

`GET /analytics/live` returns authenticated `text/event-stream`: `connected`, `click`, `heartbeat` events. Use fetch streaming (native EventSource cannot set Authorization headers):

```javascript
const response = await fetch(`${baseUrl}/api/analytics/live`, {
  headers: {Authorization: `Bearer ${token}`}, signal: abortController.signal
});
// Read response.body using TextDecoderStream; parse SSE messages separated by blank lines.
// Reconnect with backoff and refresh persistent dashboard totals after reconnect.
```

Click events include `linkId`, `code`, `device`, `browser`, `country`, `cacheHit`, `latencyNanos`, UTC timestamp, `synthetic` and ordered stages. Live events are transient; refresh dashboard history for reliable totals. QR and SSE are the two deliberate non-JSON endpoints.

## Monitoring, benchmarks and demo

| Method/path | Response/use |
|---|---|
| `GET /health` | Public database/Redis readiness; degraded Redis still permits redirects |
| `GET /cache/stats` | Availability, local hits/misses/failures, invalidations, ratio and TTL; no Redis credentials/config |
| `GET /cache/traces` | Up to 100 recent owned redirect traces for request-path visualizations |
| `POST /benchmarks` | 202 with run id; body `{"linkId":"owned UUID","iterations":500,"concurrency":4}` |
| `GET /benchmarks/{id}` | Poll `QUEUED`, `RUNNING`, `COMPLETED`, `FAILED`; structured measurement array on completion |
| `GET /benchmarks` | Latest 20 owned runs |
| `POST /demo/seed` | Six labeled demo links, 780 synthetic clicks; idempotent for an already seeded owner |

Graph benchmark `meanMs`, `medianMs`, `p95Ms`, `throughputPerSecond`, `collisions`, `cacheHitRatio` with stage names. Only graph entries whose status is `MEASURED`. `UNAVAILABLE` means no measurement; its placeholder numeric zeros must not be interpreted as performance. Concurrency is 1–8; iterations are 20–2,000. Simultaneous benchmark starts receive 429. The PostgreSQL/Redis race measures retrieval primitives, not complete redirects. Base62 generation includes a database round trip and should be labeled accordingly.

Configure `CORS_ORIGINS` for the supplied frontend origin and `BASE_URL` for externally reachable short links. Use HTTPS before exposing accounts beyond local development. Rate limits apply to public auth and redirects (120 requests per direct peer per minute per category by default). UI handling: 400 validation, 401 login/link-password prompt depending on error code, 404 missing/unauthorized ownership, 409 duplicate alias/email, 410 unavailable link, 429 retry next minute.
