import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { Link2, Plus, ChevronDown, Sparkles, SlidersHorizontal, Copy, Check, QrCode, Activity, FlaskConical, MousePointer2, Zap, LogOut, Settings2, X, LoaderCircle, CircleHelp, Radio } from 'lucide-react';
import { API_BASE, api, getToken, setToken, streamTraffic } from './api';
import { formatMs, formatNumber, initials, linkStatus, safeHttpUrl, shareUrl } from './lib.mjs';
import { TrafficChart } from './Charts';
import { AuthModal, DeleteModal, LinkModal, QrModal, SettingsModal } from './Modals';
import { LinkCard, LinksPage, type LinkActions } from './LinkCollection';
import { AnalyticsPage } from './AnalyticsPage';
import { LabPage } from './LabPage';
import { LivePage } from './LivePage';
import PublicLink from './PublicLink';
import type { Algorithm, Auth, Benchmark, CacheStats, Dashboard, Dataset, Demo, Link, LinkInput, Page, Profile, Traffic, View } from './types';

const emptyDashboard: Dashboard = { dataset: 'real', totalLinks: 0, activeLinks: 0, expiredLinks: 0, totalClicks: 0, cacheHitRatio: 0, averageRedirectLatencyMs: 0, clicksOverTime: [], popularLinks: [], devices: [], browsers: [], referrers: [], geography: [], latencyDefinition: '' };
const navigation: { id: View; label: string }[] = [{ id: 'overview', label: 'Overview' }, { id: 'links', label: 'My links' }, { id: 'analytics', label: 'Insights' }, { id: 'lab', label: 'The lab' }, { id: 'live', label: 'Live traffic' }];
type Dialog = { kind: 'auth' } | { kind: 'new'; initialUrl?: string } | { kind: 'edit' | 'qr' | 'delete'; link: Link } | { kind: 'settings' };

export default function App() {
  const match = window.location.pathname.match(/^\/r\/([^/]+)\/?$/);
  if (match) { let code = match[1]; try { code = decodeURIComponent(code); } catch { /* Resolve malformed codes through the API error state. */ } return <PublicLink code={code}/>; }
  return <Workspace />;
}

function Workspace() {
  const initialView = new URLSearchParams(window.location.search).get('view') as View;
  const [view, setView] = useState<View>(navigation.some(n => n.id === initialView) ? initialView : 'overview');
  const [profile, setProfile] = useState<Profile | null>(null), [restoring, setRestoring] = useState(!!getToken());
  const [demo, setDemo] = useState<Demo | null>(null), [dashboard, setDashboard] = useState<Dashboard>(emptyDashboard), [links, setLinks] = useState<Link[]>([]), [dataset, setDataset] = useState<Dataset>('synthetic');
  const [benchmark, setBenchmark] = useState<Benchmark | null>(null), [history, setHistory] = useState<Benchmark[]>([]), [cache, setCache] = useState<CacheStats | null>(null), [traces, setTraces] = useState<Traffic[]>([]), [events, setEvents] = useState<Traffic[]>([]), [connection, setConnection] = useState('Disconnected');
  const [health, setHealth] = useState('checking'), [dialog, setDialog] = useState<Dialog | null>(null), [toast, setToast] = useState(''), [profileMenu, setProfileMenu] = useState(false), [refreshVersion, setRefreshVersion] = useState(0), [analyticsLink, setAnalyticsLink] = useState<Link | null>(null), [linkAnalytics, setLinkAnalytics] = useState<Dashboard | null>(null), [lastCreated, setLastCreated] = useState<Link | null>(null);
  const [quickUrl, setQuickUrl] = useState(''), [algorithm, setAlgorithm] = useState<Algorithm>('BASE62'), [creating, setCreating] = useState(false), [seeding, setSeeding] = useState(false);
  const quickInput = useRef<HTMLInputElement>(null), userMenu = useRef<HTMLDivElement>(null), refreshTimer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
  const refreshSequence = useRef(0);
  const notify = useCallback((message: string) => setToast(message), []);
  const closeDialog = useCallback(() => setDialog(null), []);
  const requireAuth = useCallback(() => setDialog({ kind: 'auth' }), []);

  useEffect(() => { if (!toast) return; const timer = setTimeout(() => setToast(''), 5500); return () => clearTimeout(timer); }, [toast]);
  useEffect(() => {
    let active = true;
    fetch('/demo-workspace.json').then(r => { if (!r.ok) throw new Error(); return r.json(); }).then((data: Demo) => { if (active) setDemo(data); }).catch(() => notify('The preview couldn’t load. You can still sign in to your workspace.'));
    function check() { api<{ redis: string }>('/health').then(data => { if (active) setHealth(data.redis === 'UP' ? 'online' : 'degraded'); }).catch(() => { if (active) setHealth('offline'); }); }
    check(); const timer = setInterval(check, 30000);
    return () => { active = false; clearInterval(timer); };
  }, [notify]);
  useEffect(() => { if (!profile && demo) { setDashboard(demo.dashboard); setLinks(demo.links); setBenchmark(demo.benchmark); setHistory(demo.benchmark ? [demo.benchmark] : []); } }, [demo, profile]);
  useEffect(() => {
    if (!getToken()) return;
    api<Profile>('/users/me').then(user => { setProfile(user); setDashboard(emptyDashboard); setLinks([]); setDataset(user.email === 'demo@linkverse.local' ? 'synthetic' : 'real'); }).catch(() => { setToken(''); }).finally(() => setRestoring(false));
  }, []);
  useEffect(() => {
    const expired = () => { setToken(''); setProfile(null); setCache(null); setEvents([]); setTraces([]); setDataset('synthetic'); notify('Your session has ended. Sign in to pick up where you left off.'); };
    window.addEventListener('linkverse:session-expired', expired); return () => window.removeEventListener('linkverse:session-expired', expired);
  }, [notify]);

  const refresh = useCallback(async () => {
    if (!profile) return;
    const sequence = ++refreshSequence.current;
    const requestToken = getToken();
    const results = await Promise.allSettled([
      api<Dashboard>(`/analytics/dashboard?dataset=${dataset}`), api<Page<Link>>('/links?size=100'),
      api<CacheStats>('/cache/stats'), api<Benchmark[]>('/benchmarks'), api<Traffic[]>('/cache/traces'),
    ]);
    if (sequence !== refreshSequence.current || requestToken !== getToken()) return;
    if (results[0].status === 'fulfilled') setDashboard(results[0].value); else notify(results[0].reason.message);
    if (results[1].status === 'fulfilled') setLinks(results[1].value.items);
    if (results[2].status === 'fulfilled') setCache(results[2].value);
    if (results[3].status === 'fulfilled') { const runs = results[3].value; setHistory(runs); setBenchmark(current => current && runs.some(r => r.id === current.id && r.status === 'COMPLETED') ? runs.find(r => r.id === current.id)! : runs.find(r => r.status === 'COMPLETED') || null); }
    if (results[4].status === 'fulfilled') setTraces(results[4].value);
  }, [profile?.id, dataset, notify]);
  useEffect(() => { if (profile) void refresh(); }, [refresh, refreshVersion, profile]);
  useEffect(() => {
    if (!profile) { setConnection('Disconnected'); return; }
    const controller = new AbortController();
    void streamTraffic(controller.signal, setConnection, event => {
      setEvents(current => [event, ...current].slice(0, 50));
      clearTimeout(refreshTimer.current); refreshTimer.current = setTimeout(() => setRefreshVersion(n => n + 1), 500);
    });
    return () => { controller.abort(); clearTimeout(refreshTimer.current); };
  }, [profile?.id]);
  useEffect(() => {
    if (!profile || !analyticsLink) { setLinkAnalytics(null); return; }
    let active = true;
    api<Dashboard>(`/analytics/links/${analyticsLink.id}?dataset=${dataset}`).then(data => { if (active) setLinkAnalytics(data); }).catch(e => notify(e.message));
    return () => { active = false; };
  }, [profile?.id, analyticsLink?.id, dataset, refreshVersion, notify]);
  useEffect(() => { document.title = `${navigation.find(n => n.id === view)?.label} · LinkVerse`; }, [view]);
  useEffect(() => {
    if (!profileMenu) return;
    function close(event: MouseEvent) { if (!userMenu.current?.contains(event.target as Node)) setProfileMenu(false); }
    document.addEventListener('mousedown', close); return () => document.removeEventListener('mousedown', close);
  }, [profileMenu]);

  function navigate(next: View) { setView(next); setProfileMenu(false); setAnalyticsLink(null); window.history.replaceState({}, '', next === 'overview' ? '/' : `/?view=${next}`); window.scrollTo({ top: 0, behavior: 'smooth' }); }
  const create = useCallback(() => { if (!profile) requireAuth(); else setDialog({ kind: 'new', initialUrl: quickUrl }); }, [profile, quickUrl, requireAuth]);
  useEffect(() => { const keyboard = (event: KeyboardEvent) => { if (event.key.toLowerCase() === 'n' && !event.metaKey && !event.ctrlKey && !event.altKey && !['INPUT', 'TEXTAREA', 'SELECT'].includes((event.target as HTMLElement)?.tagName)) { event.preventDefault(); create(); } if (event.key === 'Escape') setProfileMenu(false); }; document.addEventListener('keydown', keyboard); return () => document.removeEventListener('keydown', keyboard); }, [create]);

  async function saveLink(input: LinkInput, editing?: Link) {
    if (!profile) { requireAuth(); throw new Error('Sign in to save this link to your own workspace.'); }
    const result = await api<Link>(editing ? `/links/${editing.id}` : '/links', { method: editing ? 'PUT' : 'POST', body: JSON.stringify(input) });
    if (!editing) { setLastCreated(result); setQuickUrl(''); }
    setRefreshVersion(n => n + 1); notify(editing ? 'A little update. A world of difference.' : 'Your little link is ready for the world.');
  }
  async function quickCreate(event: FormEvent) {
    event.preventDefault(); if (!safeHttpUrl(quickUrl.trim())) { notify('Paste a complete http:// or https:// address first.'); quickInput.current?.focus(); return; }
    if (!profile) { requireAuth(); return; }
    setCreating(true);
    try { await saveLink({ targetUrl: quickUrl.trim(), title: '', category: '', algorithm, androidUrl: null, iosUrl: null, password: null, active: true, oneTime: false, expiresAt: null, tags: [] }); }
    catch (e) { notify((e as Error).message); } finally { setCreating(false); }
  }
  const actions: LinkActions = {
    create,
    copy: async link => { try { await navigator.clipboard.writeText(shareUrl(link.code)); notify('Copied. Go make a connection.'); } catch { notify(`Copy this address: ${shareUrl(link.code)}`); } },
    qr: link => setDialog({ kind: 'qr', link }),
    edit: link => { if (!profile) requireAuth(); else setDialog({ kind: 'edit', link }); },
    remove: link => { if (!profile) requireAuth(); else setDialog({ kind: 'delete', link }); },
    insights: link => { if (!profile) requireAuth(); else { setAnalyticsLink(link); setView('analytics'); window.history.replaceState({}, '', '/?view=analytics'); window.scrollTo({ top: 0, behavior: 'smooth' }); } },
  };
  function authenticated(auth: Auth) { setToken(auth.accessToken); setProfile(auth.user); setLinks([]); setDashboard(emptyDashboard); setBenchmark(null); setHistory([]); setDataset(auth.user.email === 'demo@linkverse.local' ? 'synthetic' : 'real'); setDialog(null); notify(`Welcome ${auth.user.displayName.split(' ')[0]}. Make yourself at home.`); }
  async function logout() { try { await api('/auth/logout', { method: 'POST' }); } catch { /* Local sign-out must still complete. */ } finally { setToken(''); setProfile(null); setDataset('synthetic'); setCache(null); setEvents([]); setTraces([]); setLastCreated(null); setProfileMenu(false); setAnalyticsLink(null); notify('Signed out. See you around the internet.'); } }
  async function seed() { setSeeding(true); try { await api('/demo/seed', { method: 'POST' }); setDataset('synthetic'); setRefreshVersion(n => n + 1); notify('Six demo links and 780 synthetic clicks. A little inspiration, ready to explore.'); } catch (e) { notify((e as Error).message); } finally { setSeeding(false); } }
  const counts = useMemo(() => new Map(dashboard.popularLinks.map(b => [b.label, b.value])), [dashboard.popularLinks]);
  const recentLinks = [...links].sort((a, b) => Number(linkStatus(b) === 'Active') - Number(linkStatus(a) === 'Active')).slice(0, 3);
  const preview = !profile;
  const selectedData = analyticsLink && linkAnalytics ? linkAnalytics : dashboard;

  return <div className="app-shell">
    <header className="site-header"><div className="header-inner"><button className="brand" onClick={() => navigate('overview')} aria-label="LinkVerse home"><span className="brand-mark"><Link2 size={25} strokeWidth={2.5}/></span>linkverse<span className="brand-dot">.</span></button><nav aria-label="Main navigation">{navigation.map(item => <button key={item.id} className={view === item.id ? 'active' : ''} onClick={() => navigate(item.id)}>{item.label}{item.id === 'lab' && <span className="nav-lab-mark"><Sparkles size={11}/></span>}</button>)}</nav><div className="header-actions"><button className="button dark new-link-button" onClick={create}><Plus size={16}/> New link</button><div className="profile-menu" ref={userMenu}><button className="avatar-button" aria-label={profile ? 'Account menu' : 'Sign in to your workspace'} aria-expanded={profileMenu} onClick={() => profile ? setProfileMenu(!profileMenu) : requireAuth()}>{restoring ? <LoaderCircle size={17} className="spin"/> : initials(profile?.displayName || 'Demo Student')}</button>{profileMenu && profile && <div className="dropdown-menu account-dropdown"><div><strong>{profile.displayName}</strong><small>{profile.email}</small></div><button onClick={() => { setDialog({ kind: 'settings' }); setProfileMenu(false); }}><Settings2 size={16}/> My preferences</button><button onClick={logout}><LogOut size={16}/> Sign out</button></div>}</div></div></div></header>
    <main className="main-container">
      <div className="workspace-bar"><span className="workspace-name">{preview ? 'YOUR LITTLE CORNER OF THE INTERNET' : `${profile.displayName.split(' ')[0].toUpperCase()}’S LITTLE CORNER OF THE INTERNET`}</span><div className="workspace-controls"><span className={`health-indicator ${health}`}><i/>{health === 'online' ? 'All systems flowing' : health === 'degraded' ? 'Database fallback active' : health === 'checking' ? 'Finding our connection' : 'Offline preview'}</span><div className="select-wrap dataset-select"><select aria-label="Analytics dataset" value={dataset} onChange={e => { if (preview) requireAuth(); else { setDataset(e.target.value as Dataset); setAnalyticsLink(null); } }}><option value="synthetic">Demo data</option><option value="real">Real traffic</option><option value="all">All traffic</option></select><ChevronDown size={14}/></div></div></div>
      {preview && view !== 'overview' && <div className="preview-banner"><FlaskConical size={16}/><span>You’re exploring a sample workspace. Traffic is labeled synthetic; benchmarks are recorded real measurements.</span><button onClick={requireAuth}>Make it yours</button></div>}
      {view === 'overview' && <>
        <section className="hero-section"><div className="hero-copy"><span className="hero-kicker"><i/> BIG IDEAS. TINY LINKS.</span><h1>Small links.<br/><em>Bigger things.</em><svg className="hero-underline" viewBox="0 0 390 23" fill="none" aria-hidden="true"><path d="M3 14C91 3 259-2 386 12M24 21C135 12 275 8 360 17" stroke="#d8e5a3" strokeWidth="5" strokeLinecap="round"/></svg></h1><p>For the ideas worth sharing.<br/>The people worth reaching.<br/>And all the good things in between.</p><div className="hero-bottom"><span className="little-star">✳</span><span>A little link. A whole lot of possibility.</span></div></div><div className="hero-art-wrap"><div className="hero-art"><img src="/link-sculpture.png" alt="A pink glass link and a chrome link floating together on a sunset gradient"/><div className="art-label"><Link2 size={14}/> Made to connect.</div></div><svg className="orbit-doodle" viewBox="0 0 175 60" aria-hidden="true"><path d="M3 49C40-8 116-7 170 29" fill="none" stroke="currentColor" strokeWidth="1.4"/><path d="m161 19 10 10-14 4" fill="none" stroke="currentColor" strokeWidth="1.4"/></svg><div className="art-dots" aria-hidden="true">{Array.from({ length: 12 }, (_, i) => <i key={i}/>)}</div></div><div className="hero-stats"><div><strong>{demo || profile ? formatNumber(dashboard.totalClicks) : '—'}<span>↗</span></strong><small>CONNECTIONS MADE</small></div><div><strong>{demo || profile ? formatNumber(dashboard.totalLinks) : '—'}<span className="stat-dot">.</span></strong><small>LINKS IN YOUR WORLD</small></div><div><strong>{demo || profile ? Math.round(dashboard.cacheHitRatio * 100) : '—'}<span>%</span></strong><small>FINDING THE FAST LANE</small></div><span className="hero-stats-note">{preview || dataset === 'synthetic' ? 'Synthetic demo traffic' : dataset === 'all' ? 'Real + synthetic traffic' : 'Your actual traffic'}</span></div></section>
        <section className="composer-panel" aria-label="Create a short link"><div className="composer-heading"><h2>Less URL. <em>More you.</em></h2><button className="text-button" onClick={create}><SlidersHorizontal size={15}/> Make it yours</button></div><form className="quick-composer" onSubmit={quickCreate}><div className="url-input"><Link2 size={21}/><input ref={quickInput} type="url" aria-label="Long URL to shorten" placeholder="Paste a long link. We’ll take it from here." value={quickUrl} onChange={e => setQuickUrl(e.target.value)} required maxLength={2048}/></div><div className="select-wrap algorithm-select"><select aria-label="Shortening algorithm" value={algorithm} onChange={e => setAlgorithm(e.target.value as Algorithm)}><option value="BASE62">Base62</option><option value="RANDOM">Random</option><option value="HASH">Hash</option></select><ChevronDown size={15}/></div><button className="button dark shorten-button" disabled={creating}>{creating ? <LoaderCircle size={17} className="spin"/> : <Sparkles size={17}/>} Make it short</button></form>{lastCreated ? <div className="new-link-result" role="status"><Check size={16}/><span>A new connection, ready to happen.</span><a href={shareUrl(lastCreated.code)} target="_blank" rel="noreferrer">{window.location.host}/{lastCreated.code}</a><button className="icon-button" aria-label="Copy newly created link" onClick={() => actions.copy(lastCreated)}><Copy size={15}/></button><button className="icon-button" aria-label="QR code for newly created link" onClick={() => actions.qr(lastCreated)}><QrCode size={17}/></button></div> : <div className="composer-footnote"><span><Check size={13}/> Your destination, beautifully simplified.</span><span>Custom aliases <i/> QR codes <i/> A little insight</span></div>}</section>
        <section className="recent-links-section"><div className="section-heading"><div><h2>Your links, <em>all together.</em><span className="count-badge">{dashboard.totalLinks}</span></h2><p>A few small shortcuts to your next big thing.</p></div><button className="text-button view-all" onClick={() => navigate('links')}>View all links <span>+</span></button></div>{recentLinks.length ? <div className="links-grid">{recentLinks.map((link, i) => <LinkCard key={link.id} link={link} clicks={counts.get(link.code)} actions={actions} index={i}/>)}</div> : <div className="home-empty"><Link2 size={27}/><div><h3>Your first link belongs right here.</h3><p>Shorten something above to start your collection.</p></div><button className="button outline" onClick={create}>Create a link</button></div>}</section>
        <section className="overview-bottom"><div className="panel overview-traffic"><div className="panel-heading"><div><span className="eyebrow">LITTLE MOMENTS, ADDING UP</span><h2>Every click tells a story.</h2></div><span className="subtle-pill">{dataset === 'synthetic' ? 'Demo traffic' : 'Daily traffic'}</span></div><TrafficChart data={dashboard.clicksOverTime}/><div className="chart-footer"><span><i/> Connections made</span><button className="text-button" onClick={() => navigate('analytics')}>See the bigger picture</button></div></div><LabTeaser benchmark={benchmark} onOpen={() => navigate('lab')}/></section>
        {profile && dataset === 'synthetic' && dashboard.totalLinks === 0 && <div className="seed-banner"><FlaskConical size={22}/><div><h3>A little inspiration for your dashboard.</h3><p>Add six clearly labeled demo links and 780 synthetic clicks to explore.</p></div><button className="button dark" disabled={seeding} onClick={seed}>{seeding ? 'Adding demo data…' : 'Add demo data'}</button></div>}
        {preview && <div className="preview-footnote"><FlaskConical size={14}/><span>A little look around: traffic and links above are synthetic demo data. Sign in to make real connections.</span><button className="text-button" onClick={requireAuth}>Open my workspace</button></div>}
      </>}
      {view === 'links' && <LinksPage initialLinks={links} popular={dashboard.popularLinks} authenticated={!!profile} refreshVersion={refreshVersion} actions={actions} onError={notify}/>}
      {view === 'analytics' && <AnalyticsPage data={selectedData} link={analyticsLink} onClear={() => setAnalyticsLink(null)}/>}
      {view === 'lab' && <LabPage links={links} benchmark={benchmark} history={history} authenticated={!!profile} requireAuth={requireAuth} onResult={result => { setBenchmark(result); if (profile) setHistory(current => [result, ...current.filter(r => r.id !== result.id)].slice(0, 20)); }} notify={notify}/>}
      {view === 'live' && <LivePage events={events} traces={traces} cache={cache} connection={connection} links={links} authenticated={!!profile} requireAuth={requireAuth} notify={notify}/>}
    </main>
    <footer className="site-footer"><div><button className="footer-brand" onClick={() => navigate('overview')}>linkverse<span>.</span></button><span>Short links. Long stories.</span></div><div><span>Made for the possibilities.</span><a href={`${API_BASE}/swagger-ui/index.html`} target="_blank" rel="noreferrer">API docs</a><span className="keyboard-hint"><kbd>N</kbd> new link</span></div></footer>
    {toast && <div className="toast" role="status"><span className="toast-icon"><Check size={16}/></span><p>{toast}</p><button className="icon-button" aria-label="Dismiss notification" onClick={() => setToast('')}><X size={16}/></button></div>}
    {dialog?.kind === 'auth' && <AuthModal onClose={closeDialog} onSuccess={authenticated}/>}
    {dialog?.kind === 'new' && <LinkModal initialUrl={dialog.initialUrl} onClose={closeDialog} onSave={saveLink}/>}
    {dialog?.kind === 'edit' && <LinkModal link={dialog.link} onClose={closeDialog} onSave={saveLink}/>}
    {dialog?.kind === 'qr' && <QrModal link={dialog.link} onClose={closeDialog} notify={notify}/>}
    {dialog?.kind === 'delete' && <DeleteModal link={dialog.link} onClose={closeDialog} onDelete={async () => { await api(`/links/${dialog.link.id}`, { method: 'DELETE' }); setRefreshVersion(n => n + 1); if (lastCreated?.id === dialog.link.id) setLastCreated(null); notify('A little space for your next big idea.'); }}/>}
    {dialog?.kind === 'settings' && profile && <SettingsModal profile={profile} onClose={closeDialog} onSave={user => { setProfile(user); notify('Your space, a little more you.'); }}/>}
  </div>;
}

function LabTeaser({ benchmark, onOpen }: { benchmark: Benchmark | null; onOpen: () => void }) {
  const sql = benchmark?.results?.measurements.find(m => m.name === 'POSTGRESQL_ONLY' && m.status === 'MEASURED'), redis = benchmark?.results?.measurements.find(m => m.name === 'REDIS_CACHED' && m.status === 'MEASURED');
  const max = Math.max(sql?.meanMs || 0, redis?.meanMs || 0, .001);
  return <div className="lab-teaser"><div className="teaser-top"><span className="eyebrow">THE PERFORMANCE PLAYGROUND</span><span className="lab-spark">✳</span></div><h2>Don’t just feel it.<br/><em>Measure it.</em></h2><p>A little friendly competition between<br/>your links and the speed of possibility.</p>{sql && redis ? <div className="mini-race"><div><span>PostgreSQL</span><i><b style={{ width: `${sql.meanMs / max * 100}%` }}/></i><strong>{formatMs(sql.meanMs)}</strong></div><div><span>Redis cache</span><i><b style={{ width: `${redis.meanMs / max * 100}%` }}/></i><strong>{formatMs(redis.meanMs)}</strong></div><small>Recorded measurements · lower is quicker</small></div> : <div className="mini-race empty-race"><Activity size={25}/><span>Your first experiment is waiting.</span></div>}<div className="teaser-bottom"><button className="button lime" onClick={onOpen}><FlaskConical size={16}/> Enter the lab</button><span>Real numbers.<br/>No magic tricks.</span></div></div>;
}
