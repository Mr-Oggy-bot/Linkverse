export function linkStatus(link, now = Date.now()) {
  if (!link.active) return 'Inactive';
  if (link.expiresAt && new Date(link.expiresAt).getTime() <= now) return 'Expired';
  if (link.consumedAt) return 'Used';
  return 'Active';
}

export function safeHttpUrl(value) {
  try {
    const url = new URL(value);
    return ['http:', 'https:'].includes(url.protocol) && !url.username && !url.password && !/[\s\x00-\x1F]/.test(value);
  } catch { return false; }
}

export function shortHost(value) {
  try { return new URL(value).hostname.replace(/^www\./, ''); } catch { return value; }
}

export function titleFor(link) {
  return link.title?.replace(/^\[DEMO\]\s*/, '') || shortHost(link.targetUrl);
}

export function formatNumber(value = 0) { return new Intl.NumberFormat('en', { maximumFractionDigits: 1 }).format(value); }
export function formatMs(value = 0) { return `${value < 1 ? value.toFixed(3) : value.toFixed(2)} ms`; }
export function initials(name = 'Demo Student') { return name.trim().split(/\s+/).slice(0, 2).map(s => s[0]).join('').toUpperCase(); }
export function shareUrl(code, origin = window.location.origin) { return `${origin}/r/${encodeURIComponent(code)}`; }

export function filterLinks(links, search = '', status = 'all', category = '') {
  const text = search.toLowerCase();
  return links.filter(link => (!text || [link.title, link.targetUrl, link.code, ...link.tags].some(v => v?.toLowerCase().includes(text)))
    && (status === 'all' || linkStatus(link).toLowerCase() === status || (status === 'consumed' && linkStatus(link) === 'Used'))
    && (!category || link.category === category));
}

export function makeLinkInput(fields, editing = false) {
  if (!safeHttpUrl(fields.targetUrl)) throw new Error('Start with a complete http:// or https:// link.');
  for (const name of ['androidUrl', 'iosUrl']) if (fields[name] && !safeHttpUrl(fields[name])) throw new Error('Device destinations need a complete HTTP(S) address.');
  if (fields.protected && !fields.password) throw new Error('Enter the link password to keep password protection.');
  const tags = [...new Set((fields.tags || '').split(',').map(s => s.trim()).filter(Boolean))];
  if (tags.length > 10 || tags.some(t => t.length > 40)) throw new Error('Use up to 10 tags, with 40 characters per tag.');
  return {
    targetUrl: fields.targetUrl, title: fields.title || '', category: fields.category || '',
    ...(!editing && fields.alias ? { alias: fields.alias } : {}),
    ...(!editing ? { algorithm: fields.algorithm || 'BASE62' } : {}),
    androidUrl: fields.androidUrl || null, iosUrl: fields.iosUrl || null,
    password: fields.protected ? fields.password : null, active: fields.active !== false,
    oneTime: !!fields.oneTime, expiresAt: fields.expiresAt ? new Date(fields.expiresAt).toISOString() : null, tags,
  };
}

export function parseSse(buffer) {
  const normalized = buffer.replace(/\r\n/g, '\n');
  const blocks = normalized.split('\n\n');
  const remainder = blocks.pop() || '';
  const events = blocks.map(block => {
    let event = 'message'; const data = [];
    for (const line of block.split('\n')) {
      if (line.startsWith('event:')) event = line.slice(6).trim();
      if (line.startsWith('data:')) data.push(line.slice(5).trimStart());
    }
    if (!data.length) return null;
    try { return { event, data: JSON.parse(data.join('\n')) }; } catch { return null; }
  }).filter(Boolean);
  return { events, remainder };
}
