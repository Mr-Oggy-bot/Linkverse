import { useEffect, useRef, useState } from 'react';
import { FlaskConical, Play, LoaderCircle, ChevronDown, Check, Clock3, Layers3 } from 'lucide-react';
import { api, getToken } from './api';
import { BenchmarkChart, measurementLabels } from './Charts';
import { formatMs, formatNumber, titleFor } from './lib.mjs';
import type { Benchmark, Link } from './types';

export function LabPage({ links, benchmark, history, authenticated, requireAuth, onResult, notify }: { links: Link[]; benchmark: Benchmark | null; history: Benchmark[]; authenticated: boolean; requireAuth: () => void; onResult: (result: Benchmark) => void; notify: (message: string) => void }) {
  const [selected, setSelected] = useState(links[0]?.id || ''), [iterations, setIterations] = useState(200), [concurrency, setConcurrency] = useState(4), [metric, setMetric] = useState<'meanMs' | 'medianMs' | 'p95Ms'>('meanMs'), [busy, setBusy] = useState(false), [error, setError] = useState(''), [runStatus, setRunStatus] = useState('');
  const alive = useRef(true);
  useEffect(() => { alive.current = true; return () => { alive.current = false; }; }, []);
  useEffect(() => { if (!links.some(l => l.id === selected)) setSelected(links[0]?.id || ''); }, [links, selected]);
  async function run() {
    if (!authenticated) { requireAuth(); return; }
    if (!selected) { setError('Create a link before starting your first experiment.'); return; }
    setBusy(true); setError('');
    const runToken = getToken();
    try {
      let result = await api<Benchmark>('/benchmarks', { method: 'POST', body: JSON.stringify({ linkId: selected, iterations, concurrency }) });
      setRunStatus(result.status);
      const deadline = Date.now() + 75000;
      while (alive.current && !['COMPLETED', 'FAILED'].includes(result.status) && Date.now() < deadline) {
        await new Promise(resolve => setTimeout(resolve, 600));
        if (!alive.current || getToken() !== runToken) return;
        result = await api<Benchmark>(`/benchmarks/${result.id}`); setRunStatus(result.status);
      }
      if (!alive.current || getToken() !== runToken) return;
      if (result.status === 'FAILED') throw new Error(result.error || 'This experiment couldn’t finish. Try again in a moment.');
      if (result.status !== 'COMPLETED') throw new Error('The experiment is still running. Its results will appear in your history.');
      onResult(result); notify('Experiment complete. These numbers are the real deal.');
    } catch (e) { if (alive.current) setError((e as Error).message); } finally { if (alive.current) setBusy(false); }
  }
  const measurements = benchmark?.results?.measurements || [];
  return <section className="page-section lab-page">
    <div className="page-heading"><div><span className="eyebrow">WELCOME TO THE PERFORMANCE PLAYGROUND</span><h1>Less guessing.<br/><em>More proof.</em></h1><p>Put your links through their paces. See what really happens.</p></div><div className="lab-stamp"><FlaskConical size={27}/><span>CURIOUS BY DESIGN</span></div></div>
    <div className="lab-console">
      <div className="console-heading"><div className="console-icon"><FlaskConical size={25}/></div><div><h2>A friendly little speed test.</h2><p>Same destination. Five real experiments.</p></div><span className="console-badge">BOUNDED. MEASURED. HONEST.</span></div>
      <div className="lab-controls"><label>Choose a link<div className="select-wrap"><select value={selected} onChange={e => setSelected(e.target.value)} disabled={busy}><option value="" disabled>Select a destination</option>{links.map(link => <option key={link.id} value={link.id}>{titleFor(link)} · /{link.code}</option>)}</select><ChevronDown size={16}/></div></label><label>Operations<div className="select-wrap"><select value={iterations} onChange={e => setIterations(Number(e.target.value))} disabled={busy}>{[100, 200, 500, 1000, 2000].map(n => <option key={n} value={n}>{formatNumber(n)} per test</option>)}</select><ChevronDown size={16}/></div></label><label>Concurrent workers<div className="select-wrap"><select value={concurrency} onChange={e => setConcurrency(Number(e.target.value))} disabled={busy}>{[1, 2, 4, 6, 8].map(n => <option key={n} value={n}>{n} {n === 1 ? 'worker' : 'workers'}</option>)}</select><ChevronDown size={16}/></div></label><button className="button lime" disabled={busy} onClick={run}>{busy ? <LoaderCircle className="spin" size={17}/> : <Play size={16}/>} {busy ? 'Measuring…' : 'Run experiment'}</button></div>
      <div className="console-footnote"><span><Layers3 size={14}/> Isolated benchmark keys</span><span><Clock3 size={14}/> Up to 60 seconds</span><span><Check size={14}/> No invented results</span></div>
    </div>
    {error && <p className="form-error lab-error" role="alert">{error}</p>}
    {busy && <div className="experiment-running" role="status"><div className="running-orbit"><FlaskConical size={25}/></div><div><strong>{runStatus === 'QUEUED' ? 'Your experiment is lining up.' : 'A little science is happening.'}</strong><p>Actual requests are being measured. We’ll show results when every test is complete.</p></div><div className="running-wave"><i/><i/><i/><i/><i/></div></div>}
    {measurements.length ? <>
      <div className="section-heading lab-results-heading"><div><span className="eyebrow">THE NUMBERS TELL THE STORY</span><h2>Your latest experiment.</h2></div><div className="segmented small">{(['meanMs', 'medianMs', 'p95Ms'] as const).map(key => <button key={key} className={metric === key ? 'selected' : ''} onClick={() => setMetric(key)}>{key === 'meanMs' ? 'Mean' : key === 'medianMs' ? 'Median' : 'P95'}</button>)}</div></div>
      <div className="lab-results-grid"><div className="panel lab-chart"><div className="panel-heading"><h3>Latency, side by side.</h3><span className="subtle-pill">Lower is quicker</span></div><BenchmarkChart measurements={measurements} metric={metric}/></div><div className="experiment-notes"><FlaskConical size={29}/><h3>Real numbers.<br/><em>No magic tricks.</em></h3><p>A warm cache can be faster. It can also be slower. The point is finding out, not guessing.</p><div><strong>{benchmark?.results?.iterations}</strong><span>measured operations per stage</span></div><div><strong>{benchmark?.results?.concurrency}</strong><span>concurrent workers</span></div><small>{benchmark?.completedAt ? `Recorded ${new Date(benchmark.completedAt).toLocaleString('en', { dateStyle: 'medium', timeStyle: 'short' })}` : 'Recorded experiment'}</small></div></div>
      <div className="panel benchmark-table-wrap"><table className="benchmark-table"><caption>Recorded benchmark measurements. Retrieval excludes HTTP and access checks; Base62 includes sequence allocation.</caption><thead><tr><th>Experiment</th><th>Mean</th><th>Median</th><th>P95</th><th>Operations / sec</th><th>Collisions</th><th>Cache hit rate</th></tr></thead><tbody>{measurements.map(m => <tr key={m.name}><th>{measurementLabels[m.name]}</th>{m.status === 'MEASURED' ? <><td>{formatMs(m.meanMs)}</td><td>{formatMs(m.medianMs)}</td><td>{formatMs(m.p95Ms)}</td><td>{formatNumber(m.throughputPerSecond)}</td><td>{m.collisions}</td><td>{m.cacheHitRatio === null ? '—' : `${Math.round(m.cacheHitRatio * 100)}%`}</td></> : <td colSpan={6}><span className="status status-inactive">Unavailable · no samples measured</span></td>}</tr>)}</tbody></table></div>
      <p className="data-footnote">Retrieval tests exclude HTTP, access checks, and click persistence. Base62 includes a database sequence call. Short local runs vary with host load; observed collisions describe this sample only.</p>
    </> : <div className="empty-state"><div className="empty-orbit"><FlaskConical size={34}/></div><h2>Wondering what’s faster?</h2><p>Your first real experiment is a click away.</p></div>}
    {history.length > 0 && <div className="experiment-history"><h3>A little experiment history.</h3><div>{history.map(run => <button key={run.id} className={run.id === benchmark?.id ? 'history-chip selected' : 'history-chip'} disabled={run.status !== 'COMPLETED'} onClick={() => onResult(run)}><FlaskConical size={15}/><span>{new Date(run.createdAt).toLocaleDateString('en', { month: 'short', day: 'numeric' })}</span><small>{run.status === 'COMPLETED' ? `${run.results?.iterations} ops` : run.status.toLowerCase()}</small></button>)}</div></div>}
  </section>;
}
