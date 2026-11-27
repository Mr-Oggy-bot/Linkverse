import test from 'node:test';
import assert from 'node:assert/strict';
import { linkStatus, safeHttpUrl, makeLinkInput, parseSse, filterLinks, shareUrl } from '../src/lib.mjs';

test('expired and consumed links cannot appear active', () => {
  assert.equal(linkStatus({ active: true, expiresAt: '2020-01-01' }), 'Expired');
  assert.equal(linkStatus({ active: true, consumedAt: '2020-01-01' }), 'Used');
  assert.equal(linkStatus({ active: false }), 'Inactive');
});
test('navigation and creation reject unsafe schemes and embedded credentials', () => {
  for (const value of ['javascript:alert(1)', 'data:text/html,test', '//example.com', 'https://user:pass@example.com', 'https://example.com\n']) assert.equal(safeHttpUrl(value), false);
  assert.equal(safeHttpUrl('https://example.com/path?q=value'), true);
});
test('editing preserves explicit activation and one-time fields and never silently removes an existing password', () => {
  assert.throws(() => makeLinkInput({ targetUrl: 'https://example.com', protected: true }, true), /password/);
  const input = makeLinkInput({ targetUrl: 'https://example.com', protected: true, password: 'secret', active: false, oneTime: true, tags: 'java, redis, java', alias: 'unchangeable' }, true);
  assert.equal(input.active, false); assert.equal(input.oneTime, true); assert.equal(input.password, 'secret');
  assert.deepEqual(input.tags, ['java', 'redis']); assert.equal('alias' in input, false); assert.equal('algorithm' in input, false);
});
test('stream parser preserves partial events and ignores malformed messages', () => {
  const first = parseSse('event: click\r\ndata: {"code":"abc"}\r\n\r\nevent: click\ndata: {"co');
  assert.equal(first.events[0].data.code, 'abc');
  const second = parseSse(first.remainder + 'de":"def"}\n\ndata: invalid\n\n');
  assert.equal(second.events[0].data.code, 'def'); assert.equal(second.events.length, 1);
});
test('preview filters distinguish expired records and search tags', () => {
  const links = [{ active: true, title: 'Study', targetUrl: 'https://example.com', code: 'abc', category: 'Campus', tags: ['java'] }, { active: false, title: 'Old', targetUrl: 'https://example.org', code: 'def', category: 'Other', tags: [] }];
  assert.equal(filterLinks(links, 'java', 'active', 'Campus').length, 1);
  assert.equal(filterLinks(links, '', 'inactive').length, 1);
  assert.equal(shareUrl('my-code', 'http://localhost:5173'), 'http://localhost:5173/r/my-code');
});
