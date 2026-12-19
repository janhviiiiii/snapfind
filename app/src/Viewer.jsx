import { useEffect, useRef, useState } from 'react';
import { motion } from 'motion/react';
import { ArrowClockwise, CalendarPlus, CaretLeft, CaretRight, Copy, DownloadSimple, Eye, FileText, QrCode, ShareNetwork, Star, Trash, X } from '@phosphor-icons/react';
import Sheet from './Sheet.jsx';
import { Picture } from './Print.jsx';
import { useApp } from './App.jsx';
import { call, fileUrl, thumbUrl } from './api.js';
import { KINDS, calendarFile, niceName } from './kinds.js';

export default function Viewer({ id, list = [], query = '', ignore = '', onMove, onClose }) {
  const { change, trash, say, status, changed } = useApp();
  const [full, setFull] = useState(null);
  const [shown, setShown] = useState(false);
  const box = useRef(null);

  useEffect(() => {
    let gone = false;
    setShown(false);
    call(`/snaps/${id}?q=${encodeURIComponent(query)}&ignore=${ignore}`)
      .then((d) => !gone && setFull(d))
      .catch((e) => { say(e.message); onClose(); });
    box.current?.scrollTo(0, 0);
    return () => { gone = true; };
  }, [id, query, ignore]);

  const at = list.indexOf(id);
  const [from, setFrom] = useState(1); // which side the next picture comes in from
  const go = (step) => {
    if (at < 0 || !list[at + step]) return;
    setFrom(step);
    onMove(list[at + step]);
  };
  useEffect(() => {
    const on = (e) => {
      if (/INPUT|TEXTAREA|SELECT/.test(e.target.tagName)) return;
      if (e.key === 'ArrowLeft') go(-1);
      if (e.key === 'ArrowRight') go(1);
    };
    addEventListener('keydown', on);
    return () => removeEventListener('keydown', on);
  });

  if (!full) return <Sheet className="viewer" label="Opening" onClose={onClose} />;
  const s = full.card;
  const locked = status.demo;
  const hidden = s.sensitive && !shown;

  async function save(changes) {
    const card = await change(s.id, changes);
    if (card) setFull((f) => ({ ...f, card, note: changes.note ?? f.note, kindReason: changes.kind ? 'You chose this.' : f.kindReason }));
  }
  async function copy(text) {
    try {
      await navigator.clipboard.writeText(text);
      say('Copied');
    } catch {
      say("Couldn't copy here. Select the text and copy it yourself.");
    }
  }
  async function share() {
    try {
      const blob = await (await fetch(fileUrl(s.id))).blob();
      const file = new File([blob], s.name, { type: blob.type });
      await navigator.share(navigator.canShare?.({ files: [file] }) ? { files: [file] } : { title: s.name, text: full.text });
    } catch (e) {
      if (e.name !== 'AbortError') say("Couldn't share that");
    }
  }

  return (
    <Sheet className="viewer" label={niceName(s.name)} onClose={onClose}>
      <div className="stage">
        <motion.div className="swipe" key={s.id} initial={{ opacity: 0, x: from * 130, rotate: from * 5 }} animate={{ opacity: 1, x: 0, rotate: 0 }} transition={{ type: 'spring', stiffness: 230, damping: 24 }}
          drag={list.length > 1 && at >= 0 ? 'x' : false} dragConstraints={{ left: 0, right: 0 }} dragElastic={0.5} dragDirectionLock
          onDragEnd={(_, { offset, velocity }) => { if (Math.abs(offset.x) > 90 || Math.abs(velocity.x) > 500) go(offset.x < 0 ? 1 : -1); }}>
        {s.width > 0 ? (
          <div className={`photo ${hidden ? 'hidden' : ''}`} style={{ '--ratio': s.width / s.height }}>
            <img draggable="false" src={s.contentType === 'application/pdf' ? thumbUrl(s.id) : fileUrl(s.id)} alt={hidden ? 'Hidden because it looks private' : full.text.slice(0, 300)} />
            {!hidden && full.matches.flatMap((w, i) => ['fill', 'frame'].map((part) => (
              <motion.i key={`${query}-${i}-${part}`} className={`highlight ${part}`} initial={{ scaleX: 0 }} animate={{ scaleX: 1 }}
                transition={{ duration: 0.3, ease: 'easeOut', delay: 0.3 + w.y * 0.75 }}
                style={{ left: `${w.x * 100}%`, top: `${w.y * 100}%`, width: `${w.w * 100}%`, height: `${w.h * 100}%` }} />
            )))}
            {!hidden && full.matches.length > 0 && <motion.i key={`sweep-${query}`} className="scan" initial={{ top: '0%', opacity: 1 }} animate={{ top: '100%', opacity: [1, 1, 0] }} transition={{ duration: 0.85, delay: 0.25, ease: 'linear' }} />}
            {hidden && <button className="main-button reveal" onClick={() => setShown(true)}><Eye size={20} />Show it</button>}
          </div>
        ) : <div className="photo plain-text"><FileText size={56} /></div>}
        </motion.div>
        {at >= 0 && list.length > 1 && <span className="place">{at + 1} of {list.length}</span>}
        {at > 0 && <button className="round step left" aria-label="Previous" onClick={() => go(-1)}><CaretLeft size={22} /></button>}
        {at >= 0 && at < list.length - 1 && <button className="round step right" aria-label="Next" onClick={() => go(1)}><CaretRight size={22} /></button>}
      </div>

      <div className="about" ref={box} key={`about-${s.id}`}>
        <div className="actions">
          <button className="round" disabled={locked} aria-pressed={s.starred} aria-label="Star" title="Star" onClick={() => save({ starred: !s.starred })}><Star size={20} weight={s.starred ? 'fill' : 'regular'} /></button>
          <button className="round" aria-label="Copy all the text" title="Copy all the text" disabled={!full.text} onClick={() => copy(full.text)}><Copy size={20} /></button>
          {navigator.share && <button className="round" aria-label="Share" title="Share" onClick={share}><ShareNetwork size={20} /></button>}
          <a className="round" aria-label="Download the original" title="Download the original" href={fileUrl(s.id, true)}><DownloadSimple size={20} /></a>
          {!s.trashed && <button className="round" disabled={locked} aria-label="Move to trash" title="Move to trash" onClick={() => { trash(s.id); onClose(); }}><Trash size={20} /></button>}
          <button className="round close" aria-label="Close" onClick={onClose}><X size={20} /></button>
        </div>

        <input id="snap-name" className="name" aria-label="Name" defaultValue={niceName(s.name)} readOnly={locked}
          onBlur={(e) => e.target.value.trim() && e.target.value !== niceName(s.name) && save({ name: e.target.value.trim() })} />

        {s.status === 'WAITING' && <p className="quiet">Still reading this one. The details will appear soon.</p>}
        {s.status === 'FAILED' && (
          <p className="error">{s.problem} {!locked && <button className="plain" onClick={async () => { await call(`/snaps/${s.id}/retry`, { method: 'POST' }); changed(); onClose(); }}><ArrowClockwise size={16} />Try again</button>}</p>
        )}

        <div className="fields">
          <label>What it is
            <select id="snap-kind" value={s.kind} disabled={locked} onChange={(e) => save({ kind: e.target.value })}>
              {Object.entries(KINDS).map(([k, v]) => <option key={k} value={k}>{v.one}</option>)}
            </select>
          </label>
          <label>Amount in ₹
            <input id="snap-amount" type="number" min="0" step="0.01" placeholder="None" defaultValue={s.amount ?? ''} readOnly={locked}
              onBlur={(e) => e.target.value !== String(s.amount ?? '') && save({ amount: e.target.value || null })} />
          </label>
          <label>Date written in it
            <input id="snap-date" type="date" value={s.mentionedDate ?? ''} readOnly={locked} onChange={(e) => !locked && save({ mentionedDate: e.target.value || null })} />
          </label>
        </div>
        {full.kindReason && <p className="quiet">{full.kindReason}</p>}

        {s.mentionedDate && <button className="soft-button" onClick={() => calendarFile(s)}><CalendarPlus size={18} />Add to calendar</button>}
        {!hidden && <Details details={full.details} copy={copy} />}

        <Tags tags={s.tags} locked={locked} onSave={(tags) => save({ tags })} />

        <label className="block">Your note
          <textarea id="snap-note" rows="2" defaultValue={full.note} readOnly={locked} placeholder="Add something to search for later"
            onBlur={(e) => e.target.value !== full.note && save({ note: e.target.value })} />
        </label>

        {full.text && !hidden && <details className="words" open={!s.width}><summary>Text inside</summary><pre>{full.text}</pre></details>}
        {s.sensitive && !locked && <button className="plain" onClick={() => save({ sensitive: false })}>This isn't private, stop hiding it</button>}

        {full.similar.length > 0 && (
          <section className="similar">
            <h3>You might also want</h3>
            <div>{full.similar.map((x) => <button key={x.id} onClick={() => onMove(x.id)} aria-label={`Open ${niceName(x.name)}`}><Picture snap={x} /></button>)}</div>
          </section>
        )}
      </div>
    </Sheet>
  );
}

function Details({ details, copy }) {
  const web = (l) => (/^https?:/i.test(l) ? l : `https://${l}`);
  const isLink = (t) => /^https?:\/\//i.test(t);
  const items = [
    ...(details.codes ?? []).map((c) => (isLink(c)
      ? <a key={`qr-${c}`} href={c} target="_blank" rel="noopener noreferrer"><QrCode size={18} />{c}</a>
      : <button key={`qr-${c}`} title="Copy what the QR code says" onClick={() => copy(c)}><QrCode size={18} />{c}<Copy size={14} /></button>)),
    ...(details.links ?? []).map((l) => <a key={l} href={web(l)} target="_blank" rel="noopener noreferrer">{l}</a>),
    ...(details.phones ?? []).map((p) => <a key={p} href={`tel:${p.replace(/[^\d+]/g, '')}`}>{p}</a>),
    ...(details.emails ?? []).map((e) => <a key={e} href={`mailto:${e}`}>{e}</a>),
    ...(details.upi ?? []).map((u) => <button key={u} onClick={() => copy(u)}>{u}<Copy size={14} /></button>),
  ];
  return items.length ? <div className="chips">{items}</div> : null;
}

function Tags({ tags, locked, onSave }) {
  const [text, setText] = useState('');
  const add = () => {
    const t = text.trim().toLowerCase();
    if (t && !tags.includes(t)) onSave([...tags, t]);
    setText('');
  };
  return (
    <div className="block">
      <label htmlFor="new-tag">Tags</label>
      <div className="chips">
        {tags.map((t) => <span key={t} className="chip">{t}{!locked && <button aria-label={`Remove ${t}`} onClick={() => onSave(tags.filter((x) => x !== t))}><X size={13} weight="bold" /></button>}</span>)}
        {!locked && <input id="new-tag" value={text} placeholder="Add a tag" maxLength="40" onChange={(e) => setText(e.target.value)} onBlur={add}
          onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ',') { e.preventDefault(); add(); } }} />}
      </div>
    </div>
  );
}
