import { useId, useState } from 'react';
import { BarChart3, MousePointer2 } from 'lucide-react';
import type { Bucket, Measurement } from './types';
import { formatNumber, formatMs } from './lib.mjs';

export const chartColors = ['#ee967e', '#a795d6', '#b8c68d', '#7cabb2', '#e7c271', '#71839b'];

export function TrafficChart({ data, large = false }: { data: Bucket[]; large?: boolean }) {
  const [hover, setHover] = useState<number | null>(null);
  const id = useId().replace(/:/g, '');
  const width = 700, height = large ? 260 : 210, left = 40, right = 14, top = 22, bottom = 32;
  const max = Math.max(10, ...data.map(d => d.value));
  const x = (i: number) => left + (i / Math.max(data.length - 1, 1)) * (width - left - right);
  const y = (value: number) => height - bottom - value / max * (height - top - bottom);
  const points = data.map((d, i) => `${x(i)},${y(d.value)}`);
  const line = points.length ? `M${points.join(' L')}` : '';
  const fill = points.length ? `${line} L${x(data.length - 1)},${height - bottom} L${left},${height - bottom} Z` : '';
  if (!data.length) return <div className="chart-empty"><MousePointer2 size={26}/><span>Your next click starts the story.</span><small>Traffic will appear here when your links are opened.</small></div>;
  return <div className="traffic-chart">
    <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`Click history: ${data.map(d => `${d.label}: ${d.value}`).join(', ')}`}
      onPointerLeave={() => setHover(null)} onPointerMove={event => {
        const box = event.currentTarget.getBoundingClientRect();
        const relative = (event.clientX - box.left) / box.width * width;
        setHover(Math.max(0, Math.min(data.length - 1, Math.round((relative - left) / (width - left - right) * (data.length - 1)))));
      }}>
      <defs><linearGradient id={`area-${id}`} x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor="#ee967e" stopOpacity=".28"/><stop offset="100%" stopColor="#ee967e" stopOpacity=".015"/></linearGradient></defs>
      {[0, .5, 1].map(f => <g key={f}><line x1={left} x2={width - right} y1={y(max * f)} y2={y(max * f)} stroke="#eae8e2" strokeDasharray="3 5"/><text x={left - 12} y={y(max * f) + 4} textAnchor="end" className="chart-axis">{Math.round(max * f)}</text></g>)}
      <path d={fill} fill={`url(#area-${id})`}/><path d={line} fill="none" stroke="#e68e77" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"/>
      {data.map((d, i) => (i === 0 || i === data.length - 1 || i % Math.max(1, Math.round(data.length / 5)) === 0) && <text key={d.label} x={x(i)} y={height - 6} textAnchor="middle" className="chart-axis">{new Date(d.label + 'T12:00:00Z').toLocaleDateString('en', { day: 'numeric', month: 'short' })}</text>)}
      {hover !== null && data[hover] && <g><line x1={x(hover)} x2={x(hover)} y1={top} y2={height - bottom} stroke="#d9b6aa" strokeDasharray="4 4"/><circle cx={x(hover)} cy={y(data[hover].value)} r="6" fill="#e68e77" stroke="white" strokeWidth="3"/></g>}
    </svg>
    {hover !== null && data[hover] && <div className="chart-tooltip"><strong>{formatNumber(data[hover].value)} clicks</strong><span>{data[hover].label}</span></div>}
  </div>;
}

export function Distribution({ data, donut = false }: { data: Bucket[]; donut?: boolean }) {
  const total = data.reduce((sum, d) => sum + d.value, 0);
  if (!total) return <div className="small-empty"><BarChart3 size={23}/><span>No traffic to break down yet.</span></div>;
  let offset = 0;
  const stops = data.map((d, i) => { const start = offset; offset += d.value / total * 100; return `${chartColors[i % chartColors.length]} ${start}% ${offset}%`; }).join(',');
  return <div className={`distribution ${donut ? 'with-donut' : ''}`}>
    {donut && <div className="donut" style={{ background: `conic-gradient(${stops})` }}><div><strong>{formatNumber(total)}</strong><small>clicks</small></div></div>}
    <div className="distribution-rows">{data.map((d, i) => <div className="distribution-row" key={d.label}>
      <div><i style={{ background: chartColors[i % chartColors.length] }}/><span>{d.label.replace(' [synthetic]', '')}</span><strong>{Math.round(d.value / total * 100)}%</strong></div>
      {!donut && <div className="distribution-track"><span style={{ width: `${d.value / total * 100}%`, background: chartColors[i % chartColors.length] }}/></div>}
      <small>{formatNumber(d.value)} clicks</small>
    </div>)}</div>
  </div>;
}

export const measurementLabels: Record<string, string> = { POSTGRESQL_ONLY: 'PostgreSQL', REDIS_CACHED: 'Redis cache', BASE62_GENERATION: 'Base62', RANDOM_GENERATION: 'Random', HASH_GENERATION: 'Hash' };
export function BenchmarkChart({ measurements, metric }: { measurements: Measurement[]; metric: 'meanMs' | 'medianMs' | 'p95Ms' }) {
  const max = Math.max(.001, ...measurements.filter(m => m.status === 'MEASURED').map(m => m[metric]));
  return <div className="benchmark-bars">{measurements.map((m, i) => <div className="benchmark-bar-row" key={m.name}>
    <div><span>{measurementLabels[m.name] || m.name}</span><strong>{m.status === 'MEASURED' ? formatMs(m[metric]) : 'Unavailable'}</strong></div>
    <div className="benchmark-track"><span style={{ width: m.status === 'MEASURED' ? `${Math.max(1, m[metric] / max * 100)}%` : '0%', background: chartColors[i] }}/></div>
  </div>)}</div>;
}
