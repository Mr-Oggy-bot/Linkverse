# Public Docker demo through Cloudflare

The packaged React frontend and Java 21 API run in the isolated Docker deployment on loopback port 8088. Cloudflare Quick Tunnel provides a temporary public HTTPS address. PostgreSQL and Redis stay inside the local Docker network. No cloud billing account or payment verification is used.

This is a temporary public demo, not independent cloud hosting. Keep the computer awake and connected to the internet, Docker Desktop running, and the cloudflared process running. The address changes when the tunnel restarts. Quick Tunnels have no uptime guarantee and do not support SSE, so the live traffic stream may be unavailable; the normal frontend, API, links and analytics remain testable.

From the workspace root:

```powershell
.\LinkVerse\scripts\start-public-demo.ps1
```

The launcher uses the official verified executable at `.tools/cloudflared/cloudflared.exe` and the production Docker image built by `scripts/test-deployment.ps1`. It records the address and process ID in ignored `.runtime/public-demo.json`, configures backend-generated links and CORS for the actual HTTPS address, and keeps ordinary resolution rate limits enabled. The app uses isolated rehearsal data rather than exposing the development database. Open the public address and create your own account to manage links.

To stop public access while keeping the local application and data:

```powershell
.\LinkVerse\scripts\stop-public-demo.ps1
```

Only the recorded cloudflared process is stopped after its executable path is checked. Docker containers and volumes remain available. Logs, local passwords, session tokens and `.runtime` files must not be uploaded to the source repository.

Provider documentation: [Cloudflare Quick Tunnels](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/).
