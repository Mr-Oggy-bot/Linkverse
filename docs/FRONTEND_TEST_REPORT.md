# Frontend verification

The frontend is implemented in `frontend/` using React, TypeScript and Vite. The visual direction follows the user-supplied reference: an ivory editorial canvas, bold sans-serif headlines with italic serif contrast, a generated pink/chrome chain sculpture, restrained coral charts and dark navy/lime performance panels.

## Checks

Verified on **28 November 2026** using Node.js 24.19.0, TypeScript 5.9 and Vite 7.3.8.

| Check | Actual result |
|---|---|
| TypeScript + production bundle | Passed |
| Focused frontend tests | 5 passed, 0 failed |
| Real proxy/API integration tests | 6 passed, 0 failed |
| Initial npm dependency audit | 0 vulnerabilities reported |

The integration checks verified the page and generated PNG asset, a credential-free synthetic snapshot, both localhost and 127.0.0.1 origins, authenticated access and unauthenticated rejection, link creation/search/editing, a protected public resolution, the frontend public-route fallback, an actual SSE click event, all five measured benchmark stages, and real/synthetic analytics separation. The test-created links were deleted through the API during cleanup, and the test session was logged out. Its bounded benchmark remains a genuine recorded run in the account history.

The development preview is served at http://localhost:5173. The production bundle contains locally bundled fonts and artwork and does not require an external font or image CDN. The application source and supplied backend credentials were not published to GitHub or cloud hosting.

The production build runs TypeScript checking and Vite bundling. Five focused Node tests cover expiration/consumption display, unsafe navigation, protected-link editing, chunked SSE parsing and filtering. The integration suite exercises the actual local frontend proxy against the existing Java backend and cleans up only the links it creates. It requires an existing local account supplied through `LINKVERSE_TEST_EMAIL` and `LINKVERSE_TEST_PASSWORD`; credentials are not committed in the test source. Run `npm.cmd run test:integration` after setting those variables. The default test account email is `demo@linkverse.local`; its password has no source-code default.

## Browser verification limit

Chrome visual and interaction automation could not proceed: Computer Use reported that it could not determine the current browser URL confidently enough to enforce its policy. Browser control was stopped, and no alternative browser automation was used to bypass that safeguard. Desktop/mobile layout, dialogs and interaction states have been implemented, but their rendered appearance has not been visually verified in this session. The local preview remains available for manual review at http://localhost:5173.

## Data and routing

The initial preview uses an explicitly labeled synthetic snapshot containing six demo links and 780 synthetic clicks. It includes no passwords or session tokens. Its benchmark is a real recorded backend measurement. Signed-in views query the actual owner-scoped backend and expose real/synthetic/all dataset controls. Live traffic is streamed over authenticated SSE and never simulated.

Copied URLs and frontend-generated QR codes point to the frontend `/r/{code}` route. The route calls the backend public JSON resolver, handles link passwords/errors, and navigates to the validated HTTP(S) destination after successful resolution. Successful resolution records a real click and consumes one-time links. Production hosting must retain an SPA fallback for these public routes.

Vite serves both common loopback hostnames. Its same-origin development proxy forwards the backend's own origin, avoiding a mismatch between localhost and 127.0.0.1 without changing the Java application's CORS policy. Direct production API origins still require the backend's normal CORS configuration.
