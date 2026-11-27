import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link2, LoaderCircle, LockKeyhole, Globe2, Sparkles } from 'lucide-react';
import { api, ApiError } from './api';
import { safeHttpUrl } from './lib.mjs';
import type { Resolution } from './types';

export default function PublicLink({ code }: { code: string }) {
  const [state, setState] = useState<'opening' | 'password' | 'error'>('opening'), [message, setMessage] = useState(''), [password, setPassword] = useState(''), [busy, setBusy] = useState(false);
  const started = useRef(false);
  async function resolve(secret?: string) {
    setBusy(true); setMessage('');
    try {
      const result = await api<Resolution>(`/public/links/${encodeURIComponent(code)}/resolve`, { method: 'POST', ...(secret ? { body: JSON.stringify({ password: secret }) } : {}) });
      if (!safeHttpUrl(result.destination)) throw new Error('This destination cannot be opened safely.');
      setState('opening'); window.location.replace(result.destination);
    } catch (e) {
      if (e instanceof ApiError && e.code === 'LINK_PASSWORD_REQUIRED') { setState('password'); if (secret) setMessage('That password didn’t quite match. Try again.'); }
      else { setState('error'); setMessage((e as Error).message); }
      setBusy(false);
    }
  }
  useEffect(() => { if (!started.current) { started.current = true; void resolve(); } }, []);
  function submit(e: FormEvent) { e.preventDefault(); void resolve(password); }
  return <main className="public-link-page"><a className="brand" href="/"><span className="brand-mark"><Link2 size={25}/></span>linkverse<span className="brand-dot">.</span></a><div className="public-link-card"><div className="public-art"><img src="/link-sculpture.png" alt="Two beautifully connected links"/></div><div className="public-link-content"><span className="eyebrow">A LITTLE LINK. A BIGGER WORLD.</span><div className="public-state-icon">{state === 'opening' ? <LoaderCircle className="spin" size={29}/> : state === 'password' ? <LockKeyhole size={29}/> : <Globe2 size={29}/>}</div><h1>{state === 'opening' ? <>On to something <em>good.</em></> : state === 'password' ? <>Some things are <em>just for you.</em></> : <>This link took a <em>little detour.</em></>}</h1><p>{state === 'opening' ? 'Your destination is just a moment away.' : state === 'password' ? 'This connection needs a password. Enter it below to continue.' : message}</p>{state === 'password' && <form onSubmit={submit}><label>Link password<input type="password" value={password} onChange={e => setPassword(e.target.value)} autoComplete="off" required maxLength={72} autoFocus/></label>{message && <p className="form-error" role="alert">{message}</p>}<button className="button dark full" disabled={busy}>{busy ? <LoaderCircle className="spin" size={16}/> : <LockKeyhole size={16}/>} Open my destination</button></form>}{state === 'error' && <a className="button dark" href="/">Back to LinkVerse</a>}<small className="public-code">Short link · /{code}</small></div></div><p className="public-footer"><Sparkles size={14}/> Good things come together.</p></main>;
}
