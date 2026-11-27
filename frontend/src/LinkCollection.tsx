import { useEffect, useRef, useState } from 'react';
import { BookOpen, GraduationCap, Link2, MoreHorizontal, Copy, QrCode, Pencil, Trash2, BarChart3, ExternalLink, LockKeyhole, Timer, Search, Grid2X2, List, ChevronDown, Plus, LoaderCircle, Check } from 'lucide-react';
import { api } from './api';
import { filterLinks, formatNumber, linkStatus, shareUrl, shortHost, titleFor } from './lib.mjs';
import type { Bucket, Link, Page } from './types';

export type LinkActions = { copy: (link: Link) => void; qr: (link: Link) => void; edit: (link: Link) => void; remove: (link: Link) => void; insights: (link: Link) => void; create: () => void };
export function LinkCard({ link, clicks, actions, index = 0 }: { link: Link; clicks: number | undefined; actions: LinkActions; index?: number }) {
  const [menu, setMenu] = useState(false); const ref = useRef<HTMLDivElement>(null); const status = linkStatus(link);
  useEffect(() => { if (!menu) return; function close(e: MouseEvent) { if (!ref.current?.contains(e.target as Node)) setMenu(false); } document.addEventListener('mousedown', close); return () => document.removeEventListener('mousedown', close); }, [menu]);
  const Icon = link.category === 'Study' ? BookOpen : link.category === 'Campus' ? GraduationCap : Link2;
  return <article className="link-card">
    <div className="link-card-top"><div className={`link-app-icon color-${index % 4}`}><Icon size={22} strokeWidth={1.7}/></div><span className="category-label">{link.category || 'Uncategorized'}</span>
      <div className="link-menu" ref={ref}><button className="icon-button" aria-label={`More options for ${titleFor(link)}`} aria-expanded={menu} onClick={() => setMenu(!menu)}><MoreHorizontal size={21}/></button>{menu && <div className="dropdown-menu"><button onClick={() => { actions.edit(link); setMenu(false); }}><Pencil size={15}/> Edit link</button><button onClick={() => { actions.insights(link); setMenu(false); }}><BarChart3 size={15}/> View insights</button><a href={shareUrl(link.code)} target="_blank" rel="noreferrer"><Link2 size={15}/> Open link</a><button className="destructive" onClick={() => { actions.remove(link); setMenu(false); }}><Trash2 size={15}/> Delete link</button></div>}</div>
    </div>
    <h3 title={titleFor(link)}>{titleFor(link)}</h3><p className="link-target" title={link.targetUrl}>{shortHost(link.targetUrl)}{new URL(link.targetUrl).pathname !== '/' ? new URL(link.targetUrl).pathname : ''}</p>
    <div className="short-address"><a href={shareUrl(link.code)} target="_blank" rel="noreferrer">{window.location.host}<strong>/{link.code}</strong></a><button className="icon-button" aria-label={`Copy link ${link.code}`} onClick={() => actions.copy(link)}><Copy size={15}/></button></div>
    <div className="link-card-bottom"><span className={`status status-${status.toLowerCase()}`}><i/>{status}</span>{link.passwordProtected && <LockKeyhole size={13} aria-label="Password protected"/>}{link.oneTime && <Timer size={13} aria-label="One-time access"/>}{clicks === undefined ? <button className="link-clicks text-button" onClick={() => actions.insights(link)}><BarChart3 size={14}/> Insights</button> : <span className="link-clicks"><BarChart3 size={14}/>{formatNumber(clicks)} <small>clicks</small></span>}<button className="icon-button" aria-label={`QR code for ${titleFor(link)}`} onClick={() => actions.qr(link)}><QrCode size={18}/></button></div>
  </article>;
}

export function LinksPage({ initialLinks, popular, authenticated, refreshVersion, actions, onError }: { initialLinks: Link[]; popular: Bucket[]; authenticated: boolean; refreshVersion: number; actions: LinkActions; onError: (message: string) => void }) {
  const [search, setSearch] = useState(''), [status, setStatus] = useState('all'), [category, setCategory] = useState(''), [page, setPage] = useState(0), [list, setList] = useState(false), [loading, setLoading] = useState(false);
  const [result, setResult] = useState<Page<Link>>({ items: initialLinks, page: 0, size: 9, totalElements: initialLinks.length, totalPages: 1 });
  useEffect(() => {
    if (!authenticated) { const filtered = filterLinks(initialLinks, search, status, category); setResult({ items: filtered.slice(page * 9, page * 9 + 9), page, size: 9, totalElements: filtered.length, totalPages: Math.ceil(filtered.length / 9) }); return; }
    let active = true; setLoading(true);
    const timer = setTimeout(() => {
      const query = new URLSearchParams({ search, status, page: String(page), size: '9', ...(category ? { category } : {}) });
      api<Page<Link>>(`/links?${query}`).then(data => { if (active) setResult(data); }).catch(e => { if (active) onError(e.message); }).finally(() => { if (active) setLoading(false); });
    }, 220);
    return () => { active = false; clearTimeout(timer); };
  }, [search, status, category, page, authenticated, initialLinks, refreshVersion]);
  const categories = [...new Set(initialLinks.map(l => l.category).filter(Boolean))];
  const counts = new Map(popular.map(b => [b.label, b.value]));
  return <section className="page-section">
    <div className="page-heading"><div><span className="eyebrow">A HOME FOR EVERY DESTINATION</span><h1>Good links.<br/><em>Great company.</em></h1><p>Keep your corner of the internet beautifully together.</p></div><button className="button dark" onClick={actions.create}><Plus size={18}/> New link</button></div>
    <div className="collection-toolbar"><div className="search-input"><Search size={18}/><input aria-label="Search your links" placeholder="Find a link, title, or tag…" value={search} onChange={e => { setSearch(e.target.value); setPage(0); }}/></div><div className="select-wrap compact"><select aria-label="Filter link status" value={status} onChange={e => { setStatus(e.target.value); setPage(0); }}><option value="all">All statuses</option><option value="active">Active</option><option value="inactive">Inactive</option><option value="expired">Expired</option><option value="consumed">Used once</option></select><ChevronDown size={15}/></div><div className="select-wrap compact"><select aria-label="Filter category" value={category} onChange={e => { setCategory(e.target.value); setPage(0); }}><option value="">All categories</option>{categories.map(c => <option key={c}>{c}</option>)}</select><ChevronDown size={15}/></div><div className="view-toggle"><button className={!list ? 'selected' : ''} aria-label="Grid view" aria-pressed={!list} onClick={() => setList(false)}><Grid2X2 size={17}/></button><button className={list ? 'selected' : ''} aria-label="List view" aria-pressed={list} onClick={() => setList(true)}><List size={19}/></button></div></div>
    <div className="collection-summary"><span>{formatNumber(result.totalElements)} links, a world of possibilities.</span>{loading && <LoaderCircle size={16} className="spin"/>}{!authenticated && <span className="sample-label">Synthetic demo links</span>}</div>
    {result.items.length ? <div className={`links-grid ${list ? 'list-layout' : ''}`}>{result.items.map((link, i) => <LinkCard key={link.id} link={link} clicks={counts.get(link.code)} actions={actions} index={i}/>)}</div> : <div className="empty-state"><div className="empty-orbit"><Link2 size={35}/></div><h2>{search || status !== 'all' || category ? 'This link is playing hide-and-seek.' : 'A blank canvas. For now.'}</h2><p>{search || status !== 'all' || category ? 'Try a different search or give your filters a little breathing room.' : 'Your first link is the beginning of something good.'}</p><button className="button dark" onClick={() => { if (search || status !== 'all' || category) { setSearch(''); setStatus('all'); setCategory(''); } else actions.create(); }}>{search || status !== 'all' || category ? 'Clear the filters' : 'Create my first link'}</button></div>}
    {result.totalPages > 1 && <div className="pagination"><button className="button outline" disabled={!page} onClick={() => setPage(page - 1)}>Previous</button><span>Page {page + 1} of {result.totalPages}</span><button className="button outline" disabled={page >= result.totalPages - 1} onClick={() => setPage(page + 1)}>Next</button></div>}
    <div className="collection-note"><Check size={15}/><span>A little organized. A lot more you.</span><small>Open a link’s insights for its complete traffic story.</small></div>
  </section>;
}
