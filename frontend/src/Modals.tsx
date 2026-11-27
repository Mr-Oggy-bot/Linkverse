import { useEffect, useId, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { X, Link2, Sparkles, LockKeyhole, Copy, Download, Check, Eye, EyeOff, LoaderCircle, Trash2, ChevronDown } from 'lucide-react';
import QRCode from 'qrcode';
import { api } from './api';
import { makeLinkInput, shareUrl, titleFor } from './lib.mjs';
import type { Algorithm, Auth, Link, LinkInput, Profile } from './types';

export function Modal({ title, onClose, children, wide = false }: { title: string; onClose: () => void; children: ReactNode; wide?: boolean }) {
  const id = useId(), panel = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const previous = document.activeElement as HTMLElement | null;
    const overflow = document.body.style.overflow; document.body.style.overflow = 'hidden';
    const timer = setTimeout(() => panel.current?.querySelector<HTMLElement>('input,button,select')?.focus(), 40);
    function onKey(event: KeyboardEvent) {
      if (event.key === 'Escape') onClose();
      if (event.key === 'Tab') {
        const elements = panel.current?.querySelectorAll<HTMLElement>('button:not(:disabled),input:not(:disabled),select:not(:disabled),a[href],textarea:not(:disabled)');
        if (!elements?.length) return;
        const first = elements[0], last = elements[elements.length - 1];
        if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); }
        else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); }
      }
    }
    document.addEventListener('keydown', onKey);
    return () => { clearTimeout(timer); document.body.style.overflow = overflow; document.removeEventListener('keydown', onKey); previous?.focus(); };
  }, [onClose]);
  return <div className="modal-backdrop" onMouseDown={e => { if (e.target === e.currentTarget) onClose(); }}>
    <div className={`modal ${wide ? 'modal-wide' : ''}`} role="dialog" aria-modal="true" aria-labelledby={id} ref={panel}>
      <div className="modal-top"><h2 id={id}>{title}</h2><button className="icon-button" aria-label="Close dialog" onClick={onClose}><X size={20}/></button></div>{children}
    </div>
  </div>;
}

export function AuthModal({ onClose, onSuccess }: { onClose: () => void; onSuccess: (auth: Auth) => void }) {
  const [register, setRegister] = useState(false), [busy, setBusy] = useState(false), [error, setError] = useState(''), [showPassword, setShowPassword] = useState(false);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError('');
    const fields = new FormData(event.currentTarget);
    try { const auth = await api<Auth>(register ? '/auth/register' : '/auth/login', { method: 'POST', body: JSON.stringify({ email: fields.get('email'), password: fields.get('password'), ...(register ? { displayName: fields.get('name') } : {}) }) }); onSuccess(auth); }
    catch (e) { setError((e as Error).message); } finally { setBusy(false); }
  }
  return <Modal title={register ? 'Make yourself at home.' : 'Your links missed you.'} onClose={onClose} wide>
    <div className="auth-layout"><div className="auth-art"><img src="/link-sculpture.png" alt="Interlocking pink glass and chrome links"/><div><span className="eyebrow">A LITTLE MORE CONNECTED</span><p>Good things<br/>come <em>together.</em></p></div></div>
      <form className="auth-form" onSubmit={submit}>
        <div className="segmented"><button type="button" className={!register ? 'selected' : ''} onClick={() => { setRegister(false); setError(''); }}>Sign in</button><button type="button" className={register ? 'selected' : ''} onClick={() => { setRegister(true); setError(''); }}>Create account</button></div>
        <p className="muted">A space for your links, ideas, and everything they become.</p>
        {register && <label>Your name<input name="name" autoComplete="name" placeholder="What should we call you?" required maxLength={80}/></label>}
        <label>Email address<input name="email" type="email" autoComplete="email" placeholder="you@example.com" required maxLength={254}/></label>
        <label>Password<div className="password-field"><input name="password" type={showPassword ? 'text' : 'password'} autoComplete={register ? 'new-password' : 'current-password'} placeholder={register ? 'At least 10 characters' : 'Your password'} required minLength={register ? 10 : undefined} maxLength={72}/><button type="button" className="icon-button" aria-label={showPassword ? 'Hide password' : 'Show password'} onClick={() => setShowPassword(!showPassword)}>{showPassword ? <EyeOff size={17}/> : <Eye size={17}/>}</button></div></label>
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="button dark full" disabled={busy}>{busy ? <LoaderCircle className="spin" size={17}/> : <Link2 size={17}/>} {register ? 'Create my workspace' : 'Open my workspace'}</button>
        <small className="auth-note">Your workspace stays yours. Always.</small>
      </form>
    </div>
  </Modal>;
}

type Fields = { targetUrl: string; title: string; category: string; alias: string; algorithm: Algorithm; androidUrl: string; iosUrl: string; protected: boolean; password: string; active: boolean; oneTime: boolean; expiresAt: string; tags: string };
function localDate(value: string | null) { if (!value) return ''; const d = new Date(value); return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16); }
export function LinkModal({ link, initialUrl = '', onClose, onSave }: { link?: Link; initialUrl?: string; onClose: () => void; onSave: (input: LinkInput, link?: Link) => Promise<void> }) {
  const [fields, setFields] = useState<Fields>({ targetUrl: link?.targetUrl || initialUrl, title: link?.title || '', category: link?.category || '', alias: link?.code || '', algorithm: link?.algorithm || 'BASE62', androidUrl: link?.androidUrl || '', iosUrl: link?.iosUrl || '', protected: link?.passwordProtected || false, password: '', active: link?.active ?? true, oneTime: link?.oneTime || false, expiresAt: localDate(link?.expiresAt || null), tags: link?.tags.join(', ') || '' });
  const [busy, setBusy] = useState(false), [error, setError] = useState(''), [advanced, setAdvanced] = useState(!!link);
  const update = (name: keyof Fields, value: string | boolean) => setFields(current => ({ ...current, [name]: value }));
  async function submit(event: FormEvent) { event.preventDefault(); setError(''); setBusy(true); try { await onSave(makeLinkInput(fields, !!link) as LinkInput, link); onClose(); } catch (e) { setError((e as Error).message); } finally { setBusy(false); } }
  return <Modal title={link ? 'Give this link a little love.' : 'Something good starts here.'} onClose={onClose} wide>
    <form onSubmit={submit} className="link-form">
      <p className="muted">{link ? 'Update the destination, give it a new name, or make it a little more personal.' : 'One long URL. Endless possibilities.'}</p>
      <label>Destination URL<input type="url" required value={fields.targetUrl} onChange={e => update('targetUrl', e.target.value)} placeholder="https://your-next-good-idea.com" maxLength={2048}/></label>
      <div className="form-grid"><label>Link title<input value={fields.title} onChange={e => update('title', e.target.value)} maxLength={120} placeholder="Give it a memorable name"/></label><label>Custom alias {link && <small>(fixed)</small>}<input value={fields.alias} onChange={e => update('alias', e.target.value)} disabled={!!link} pattern="[A-Za-z0-9_-]{3,40}" maxLength={40} placeholder="your-good-idea"/></label></div>
      <div className="form-grid"><label>Category<input value={fields.category} onChange={e => update('category', e.target.value)} maxLength={60} placeholder="Work, study, inspiration…"/></label><label>Shortening style<div className="select-wrap"><select value={fields.algorithm} disabled={!!link} onChange={e => update('algorithm', e.target.value)}><option value="BASE62">Base62 · neat & sequential</option><option value="RANDOM">Random · a little unpredictable</option><option value="HASH">Hash · uniquely yours</option></select><ChevronDown size={16}/></div></label></div>
      <button className="text-button advanced-toggle" type="button" onClick={() => setAdvanced(!advanced)} aria-expanded={advanced}><Sparkles size={15}/> A few more possibilities <ChevronDown size={15} className={advanced ? 'rotated' : ''}/></button>
      {advanced && <div className="advanced-fields">
        <div className="form-grid"><label>Expires on<input type="datetime-local" value={fields.expiresAt} onChange={e => update('expiresAt', e.target.value)}/></label><label>Tags <small>(comma separated)</small><input value={fields.tags} onChange={e => update('tags', e.target.value)} placeholder="creative, university, launch"/></label></div>
        <div className="form-grid"><label>Android destination<input type="url" value={fields.androidUrl} onChange={e => update('androidUrl', e.target.value)} placeholder="Optional Android URL" maxLength={2048}/></label><label>iPhone / iPad destination<input type="url" value={fields.iosUrl} onChange={e => update('iosUrl', e.target.value)} placeholder="Optional iOS URL" maxLength={2048}/></label></div>
        <div className="toggle-row"><label className="check-label"><input type="checkbox" checked={fields.active} onChange={e => update('active', e.target.checked)}/> Link is active</label><label className="check-label"><input type="checkbox" checked={fields.oneTime} onChange={e => update('oneTime', e.target.checked)}/> One-time access</label><label className="check-label"><input type="checkbox" checked={fields.protected} onChange={e => update('protected', e.target.checked)}/> <LockKeyhole size={14}/> Password protection</label></div>
        {fields.protected && <label>Link password<input type="password" value={fields.password} minLength={4} maxLength={72} required autoComplete="new-password" onChange={e => update('password', e.target.value)} placeholder={link?.passwordProtected ? 'Re-enter to keep password protection' : 'At least 4 characters'}/>{link?.passwordProtected && <small>For your privacy, the current password cannot be retrieved. Re-enter it to keep protection.</small>}</label>}
        {link?.consumedAt && <p className="notice">This one-time link has already been used. Its consumption cannot be reset.</p>}
      </div>}
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="modal-actions"><button type="button" className="button outline" onClick={onClose}>Never mind</button><button className="button dark" disabled={busy}>{busy ? <LoaderCircle size={17} className="spin"/> : <Link2 size={17}/>} {link ? 'Save this link' : 'Make it short'}</button></div>
    </form>
  </Modal>;
}

export function QrModal({ link, onClose, notify }: { link: Link; onClose: () => void; notify: (text: string) => void }) {
  const [image, setImage] = useState(''), [error, setError] = useState(''); const url = shareUrl(link.code);
  useEffect(() => { let alive = true; QRCode.toDataURL(url, { width: 600, margin: 2, color: { dark: '#202c40', light: '#ffffff' } }).then(src => { if (alive) setImage(src); }).catch(() => setError('The code could not be generated. Please try again.')); return () => { alive = false; }; }, [url]);
  return <Modal title="A little code. A new connection." onClose={onClose}><div className="qr-body"><p className="muted">{titleFor(link)}</p><div className="qr-frame">{image ? <img src={image} alt={`QR code for ${url}`}/> : error ? <p role="alert">{error}</p> : <LoaderCircle className="spin"/>}</div><code>{url}</code><div className="qr-actions"><button className="button outline" onClick={async () => { try { await navigator.clipboard.writeText(url); notify('Copied. Go make a connection.'); } catch { notify('Your browser couldn’t copy this link. Select the address above.'); } }}><Copy size={16}/> Copy link</button><a className="button dark" href={image || undefined} download={`linkverse-${link.code}.png`} aria-disabled={!image}><Download size={16}/> Save QR code</a></div></div></Modal>;
}

export function DeleteModal({ link, onClose, onDelete }: { link: Link; onClose: () => void; onDelete: () => Promise<void> }) {
  const [busy, setBusy] = useState(false), [error, setError] = useState('');
  return <Modal title="Let this one go?" onClose={onClose}><div className="delete-content"><div className="delete-icon"><Trash2 size={28}/></div><p><strong>{titleFor(link)}</strong> and its click history will be permanently deleted. Existing copies of the short link will stop working.</p>{error && <p className="form-error" role="alert">{error}</p>}<div className="modal-actions"><button className="button outline" onClick={onClose}>Keep my link</button><button className="button danger" disabled={busy} onClick={async () => { setBusy(true); try { await onDelete(); onClose(); } catch (e) { setError((e as Error).message); setBusy(false); } }}>{busy ? <LoaderCircle className="spin" size={16}/> : <Trash2 size={16}/>} Delete link</button></div></div></Modal>;
}

export function SettingsModal({ profile, onClose, onSave }: { profile: Profile; onClose: () => void; onSave: (profile: Profile) => void }) {
  const [name, setName] = useState(profile.displayName), [timezone, setTimezone] = useState(profile.timezone), [busy, setBusy] = useState(false), [error, setError] = useState('');
  return <Modal title="Make yourself comfortable." onClose={onClose}><form className="settings-form" onSubmit={async e => { e.preventDefault(); setBusy(true); try { onSave(await api<Profile>('/users/me', { method: 'PUT', body: JSON.stringify({ displayName: name, timezone }) })); onClose(); } catch (err) { setError((err as Error).message); } finally { setBusy(false); } }}><p className="muted">The little details that make this space yours.</p><label>Your name<input required maxLength={80} value={name} onChange={e => setName(e.target.value)}/></label><label>Email address<input value={profile.email} disabled/></label><label>Time zone<input required value={timezone} onChange={e => setTimezone(e.target.value)} placeholder="Asia/Kolkata" maxLength={60}/><small>Use an IANA time zone, such as Asia/Kolkata or Europe/London.</small></label>{error && <p className="form-error" role="alert">{error}</p>}<button className="button dark full" disabled={busy}>{busy ? <LoaderCircle size={16} className="spin"/> : <Check size={16}/>} Save my preferences</button></form></Modal>;
}
