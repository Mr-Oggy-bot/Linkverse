import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { parseSse } from '../src/lib.mjs';

const base = process.env.LINKVERSE_FRONTEND_URL || 'http://127.0.0.1:5173';
const email = process.env.LINKVERSE_TEST_EMAIL || 'demo@linkverse.local';
const password = process.env.LINKVERSE_TEST_PASSWORD;
let token = '', link;
const created = [];
async function request(path, options = {}) {
  const headers = { Origin: base, ...(token ? { Authorization: `Bearer ${token}` } : {}), ...(options.body ? { 'Content-Type': 'application/json' } : {}), ...options.headers };
  const response = await fetch(`${base}/api${path}`, { ...options, headers, signal: options.signal || AbortSignal.timeout(10000) });
  const body = await response.json();
  return { response, body, data: body.data };
}
before(async () => {
  assert.ok(password, 'Set LINKVERSE_TEST_PASSWORD for an existing local test account.');
  const result = await request('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) });
  assert.equal(result.response.status, 200, JSON.stringify(result.body)); token = result.data.accessToken;
});
after(async () => {
  for (const id of created) { const result = await request(`/links/${id}`, { method: 'DELETE' }); assert.equal(result.response.status, 200); }
  if (token) { const result = await request('/auth/logout', { method: 'POST' }); assert.equal(result.response.status, 200); }
});
test('preview, generated art and credential-free synthetic snapshot are served', async () => {
  const html = await fetch(base); assert.equal(html.status, 200); assert.match(await html.text(), /id="root"/);
  const image = await fetch(`${base}/link-sculpture.png`); assert.equal(image.status, 200);
  assert.deepEqual([...new Uint8Array(await image.arrayBuffer()).slice(0, 4)], [137, 80, 78, 71]);
  const snapshot = await (await fetch(`${base}/demo-workspace.json`)).json();
  assert.equal(snapshot.kind, 'synthetic'); assert.equal(snapshot.dashboard.totalClicks, 780);
  assert.doesNotMatch(JSON.stringify(snapshot), /"(?:password|passwordHash|accessToken)"\s*:/);
});
test('same-origin hosting preserves authenticated access and rejects missing Bearer tokens', async () => {
  const origins = process.env.LINKVERSE_SAME_ORIGIN === '1' ? [base] : ['http://localhost:5173', 'http://127.0.0.1:5173'];
  for (const origin of origins) {
    const profile = await request('/users/me', { headers: { Origin: origin } });
    assert.equal(profile.response.status, 200); assert.equal(profile.data.email, email);
  }
  const denied = await request('/users/me', { headers: { Authorization: '' } }); assert.equal(denied.response.status, 401);
});
test('link creation, search, public password resolution and editing use the actual backend', async () => {
  const alias = `fe-${randomUUID().slice(0, 10)}`;
  const input = { targetUrl: 'https://example.com/frontend-verification', title: 'Frontend integration verification', category: 'Frontend tests', alias, algorithm: 'RANDOM', password: 'link-test-pass', tags: ['frontend-verification'], active: true, oneTime: false };
  const result = await request('/links', { method: 'POST', body: JSON.stringify(input) });
  assert.equal(result.response.status, 201, JSON.stringify(result.body)); link = result.data; created.push(link.id);
  const listed = await request('/links?search=Frontend%20integration&category=Frontend%20tests&tag=frontend-verification');
  assert.ok(listed.data.items.some(item => item.id === link.id));
  const page = await fetch(`${base}/r/${link.code}`, { headers: { Accept: 'text/html' } }); assert.equal(page.status, 200); assert.match(await page.text(), /id="root"/);
  const locked = await request(`/public/links/${link.code}/resolve`, { method: 'POST' }); assert.equal(locked.response.status, 401);
  const resolved = await request(`/public/links/${link.code}/resolve`, { method: 'POST', body: JSON.stringify({ password: 'link-test-pass' }) });
  assert.equal(resolved.response.status, 200); assert.equal(resolved.data.destination, input.targetUrl);
  const updated = await request(`/links/${link.id}`, { method: 'PUT', body: JSON.stringify({ ...input, alias: undefined, algorithm: undefined, targetUrl: 'https://example.com/frontend-updated', title: 'Updated frontend verification' }) });
  assert.equal(updated.response.status, 200); assert.equal(updated.data.passwordProtected, true); link = updated.data;
  const editedResolution = await request(`/public/links/${link.code}/resolve`, { method: 'POST', body: JSON.stringify({ password: 'link-test-pass' }) });
  assert.equal(editedResolution.response.status, 200); assert.equal(editedResolution.data.destination, 'https://example.com/frontend-updated');
});
test('authenticated SSE survives the frontend proxy and delivers a real click event', { skip: process.env.LINKVERSE_SKIP_SSE === '1' ? 'Cloudflare Quick Tunnels do not support SSE' : false }, async () => {
  const controller = new AbortController(); const timer = setTimeout(() => controller.abort(), 10000);
  const response = await fetch(`${base}/api/analytics/live`, { headers: { Authorization: `Bearer ${token}` }, signal: controller.signal });
  assert.equal(response.status, 200);
  const reader = response.body.getReader(); let buffer = '';
  try {
    const clicked = await request(`/public/links/${link.code}/resolve`, { method: 'POST', body: JSON.stringify({ password: 'link-test-pass' }) }); assert.equal(clicked.response.status, 200);
    const decoder = new TextDecoder(); let received = false;
    while (!received) {
      const chunk = await reader.read(); assert.equal(chunk.done, false);
      const parsed = parseSse(buffer + decoder.decode(chunk.value, { stream: true })); buffer = parsed.remainder;
      received = parsed.events.some(event => event.event === 'click' && event.data.code === link.code && event.data.synthetic === false);
    }
    assert.ok(received);
  } finally { clearTimeout(timer); await reader.cancel().catch(() => {}); controller.abort(); }
});
test('benchmark controls return real measurements through the frontend proxy', async () => {
  let result = await request('/benchmarks', { method: 'POST', body: JSON.stringify({ linkId: link.id, iterations: 20, concurrency: 2 }) });
  assert.equal(result.response.status, 202); const id = result.data.id;
  for (let attempt = 0; attempt < 80 && !['COMPLETED', 'FAILED'].includes(result.data.status); attempt++) {
    await new Promise(resolve => setTimeout(resolve, 250)); result = await request(`/benchmarks/${id}`);
  }
  assert.equal(result.data.status, 'COMPLETED', JSON.stringify(result.body));
  assert.equal(result.data.results.measurements.length, 5);
  for (const measured of result.data.results.measurements) { assert.equal(measured.status, 'MEASURED'); assert.equal(measured.samples, 20); assert.ok(measured.meanMs > 0); }
});
test('dataset controls keep synthetic analytics separate from actual clicks', async () => {
  const synthetic = await request('/analytics/dashboard?dataset=synthetic'); assert.equal(synthetic.response.status, 200); assert.equal(synthetic.data.totalClicks, 780);
  const real = await request(`/analytics/links/${link.id}?dataset=real`); assert.equal(real.response.status, 200); assert.ok(real.data.totalClicks >= 2);
  const cache = await request('/cache/stats'); assert.equal(cache.response.status, 200); assert.equal(cache.data.available, true);
});
