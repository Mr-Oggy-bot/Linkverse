# Free-tier deployment

Current status (28 November 2026): the approved source upload to private GitHub is complete. Render CLI sign-in succeeded, but its free PostgreSQL creation request was blocked by HTTP 402 requiring payment verification; no Render resources were created. The selected temporary route is [Docker with Cloudflare Quick Tunnel](PUBLIC_DEMO.md), verified through its public HTTPS address. It requires the local computer to remain online.

The deployment package runs the built React frontend and the Java 21 API in **one container and one web service**. PostgreSQL and Redis-compatible caching stay separate. The browser uses relative `/api` requests, so published pages never call the visitor's localhost. Browser navigation to `/r/{code}` loads the frontend password/error flow; API clients retain the original HTTP 302 behavior.

## Render configuration

`render.yaml` declares exactly three resources, each explicitly using `plan: free`:

- `linkverse-web`: the multi-stage `Dockerfile`, health check `/api/health`, cloud profile and bundled frontend.
- `linkverse-postgres`: PostgreSQL 16, accessed through the private network.
- `linkverse-cache`: free Key Value with loss-tolerant eviction; PostgreSQL remains authoritative.

The cloud profile uses a 256 MB Java heap, bounded native/metaspace settings, fewer HTTP threads, and Redis URL support. The Docker process runs as an unprivileged user. Render injects database credentials through datastore references. The entrypoint converts the PostgreSQL URI to JDBC form using separately supplied user/password values and uses `RENDER_EXTERNAL_URL` for backend-generated short links and QR codes. No credentials belong in source files or the Blueprint.

Render requires an authenticated account and an accessible source repository (or an already published container image). A Render integration is optional: from VS Code, use the official Render CLI and authorize it in your browser with `render login`. The project brief prohibited automatic GitHub pushes, so a private repository upload requires explicit permission before it occurs.

All resources must remain on their free plans. Do not enable paid instances, paid disks, replicas, paid previews or overage options. No cloud account has been charged or upgraded as part of preparing these files.

Free hosting has material limits: Render web services sleep after inactivity; the free PostgreSQL instance expires after 30 days; the free cache is not persistent. This is suitable for a college demonstration, not a promise of permanent free database hosting. Current provider references: [free services](https://render.com/docs/free), [Java hosting](https://render.com/hosting/java), [Blueprint reference](https://render.com/docs/blueprint-spec).

## Local deployment rehearsal

The current package passed 29 backend tests, six full-container integration checks and the provider Blueprint schema check. See [DEPLOYMENT_TEST_REPORT.md](DEPLOYMENT_TEST_REPORT.md) for the actual results. These checks verify readiness; they do not constitute an internet deployment.

```powershell
# From LinkVerse/
.\scripts\test-deployment.ps1
```

This builds the actual production container and runs it against isolated PostgreSQL and a 25 MB Redis cache. The app is capped at 512 MB RAM. Only the app is exposed, on loopback port 8088. Generated local datastore passwords are kept in ignored `.runtime/deploy-check.env`; they are never printed. The script creates an isolated test account, seeds labeled data, and runs the frontend/API integration suite against the complete container. It does not create or publish cloud resources and does not touch existing development volumes.

To stop the rehearsal without deleting its volume:

```powershell
docker compose --env-file .runtime/deploy-check.env -f deploy/compose.check.yml stop
```

## Publication checks

`scripts/package-deployment.ps1` creates `.runtime/linkverse-deployment-source.zip`, containing the project source with Docker/Render configuration, excluding real environment files, private keys, local runtime/database data, dependencies and generated builds. It does not upload or push anything. If a source repository is authorized, upload the archive's contents as the repository root so `render.yaml` and `Dockerfile` are at that root.

After authorized deployment, verify the returned HTTPS domain, `/api/health`, all frontend assets, registration/login, ownership, browser password routes, normal API redirects, QR downloads, analytics, SSE and a bounded benchmark. Create a fresh cloud demo account rather than copying private local accounts or database volumes. If desired, re-export the synthetic guest snapshot from that cloud account so its sample link codes match the deployed database. Never describe a localhost rehearsal as an internet deployment.
