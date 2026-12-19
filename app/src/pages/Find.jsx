import { useEffect, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import { ClockCounterClockwise, MagnifyingGlass, Microphone, X } from '@phosphor-icons/react';
import { useApp } from '../App.jsx';
import { call, isPhoneApp } from '../api.js';
import Desk from '../Desk.jsx';
import Headline from '../Headline.jsx';
import Pile, { EmptyPile } from '../Pile.jsx';
import Print from '../Print.jsx';
import Reader from '../Reader.jsx';
import Kinds from '../Kinds.jsx';
import { useTypedHint } from '../useTypedHint.js';

const IDEAS = ['payments above 500', 'null pointer', 'train ticket', 'bills last month', 'who has the speaker'];
// Voice search needs a full browser. The phone app's built-in one can't do it.
const Speech = isPhoneApp ? null : window.SpeechRecognition ?? window.webkitSpeechRecognition;

export default function Find() {
  const { version, open, add, say, changed, status } = useApp();
  const recentKey = status.demo ? 'recent-demo' : 'recent';
  const [q, setQ] = useState('');
  const [kind, setKind] = useState(null);
  const [ignore, setIgnore] = useState([]);
  const [res, setRes] = useState(null);
  const [recent, setRecent] = useState(() => JSON.parse(localStorage.getItem(recentKey) ?? '[]'));
  const [listening, setListening] = useState(false);
  const [typing, setTyping] = useState(false);
  const input = useRef(null);

  useEffect(() => {
    const stop = new AbortController();
    const timer = setTimeout(() => {
      const params = new URLSearchParams({ q, ignore: ignore.join(',') });
      if (kind) params.set('kind', kind);
      call(`/search?${params}`, { signal: stop.signal }).then((r) => setRes({ ...r, q })).catch((e) => e.name !== 'AbortError' && say(e.message));
    }, q ? 140 : 0);
    return () => { clearTimeout(timer); stop.abort(); };
  }, [q, kind, ignore, version, say]);

  useEffect(() => {
    const on = (e) => {
      if (e.key === '/' && !/INPUT|TEXTAREA|SELECT/.test(e.target.tagName) && !document.querySelector('dialog[open]')) {
        e.preventDefault();
        input.current.focus();
      }
    };
    addEventListener('keydown', on);
    return () => removeEventListener('keydown', on);
  }, []);

  function type(text) {
    setQ(text);
    setIgnore([]);
    setKind(null);
  }
  function remember() {
    const text = q.trim();
    if (text.length < 3) return;
    const next = [text, ...recent.filter((r) => r !== text)].slice(0, 5);
    localStorage.setItem(recentKey, JSON.stringify(next));
    setRecent(next);
  }
  function listen() {
    const rec = new Speech();
    rec.lang = 'en-IN';
    rec.onresult = (e) => type(e.results[0][0].transcript);
    rec.onerror = () => say("Didn't catch that. Try again, or type it.");
    rec.onend = () => setListening(false);
    setListening(true);
    rec.start();
  }

  const searching = q.trim() !== '';
  useTypedHint(input, !typing && q === '');
  const searched = Boolean(res?.q.trim()); // until the first answer arrives, the pile stays put
  const snaps = res?.snaps ?? [];
  const show = (id) => { remember(); open({ id, list: snaps.map((s) => s.id), query: q, ignore: ignore.join(',') }); };
  const empty = res && !searching && res.total === 0 && !status.waiting;

  return (
    <div className={`find ${searching ? 'searching' : ''}`}>
      <Headline still={searching} />
      <motion.form layout="position" className="search" role="search" onSubmit={(e) => { e.preventDefault(); remember(); input.current.blur(); }}>
        <MagnifyingGlass size={26} weight="bold" />
        <input ref={input} id="search" type="search" enterKeyHint="search" autoComplete="off" aria-label="Search your snaps"
          placeholder="Any words you remember" value={q} onFocus={() => setTyping(true)} onBlur={() => setTyping(false)} onChange={(e) => type(e.target.value)} />
        {searching && res?.q !== q && <i className="seeking" aria-hidden="true" />}
        {searching && <button type="button" aria-label="Clear" onClick={() => { type(''); input.current.focus(); }}><X size={20} /></button>}
        {Speech && <button type="button" aria-label="Search by voice" title="Uses your browser's speech service" className={listening ? 'listening' : ''} onClick={listen}><Microphone size={22} weight={listening ? 'fill' : 'regular'} /></button>}
      </motion.form>

      {!searching && res && !empty && (
        <div className="ideas">
          {recent.map((r) => <button key={`r-${r}`} onClick={() => type(r)}><ClockCounterClockwise size={15} />{r}</button>)}
          {IDEAS.filter((i) => !recent.includes(i)).slice(0, Math.max(2, 5 - recent.length)).map((i) => <button key={i} onClick={() => type(i)}>{i}</button>)}
        </div>
      )}

      {searched && searching && (
        <div className="result-bar">
          {res.understood.map((p) => (
            <span key={p.type} className="chip solid">{p.label}
              <button aria-label={`Don't filter by ${p.label}`} title="Search for the word instead" onClick={() => setIgnore([...ignore, p.type])}><X size={13} weight="bold" /></button>
            </span>
          ))}
          <span className="count" role="status">{res.total === 0 ? 'Nothing yet' : `${res.total} found in ${Math.max(1, res.tookMs)} ms`}</span>
          <Kinds counts={res.kinds} value={kind} onPick={setKind} />
        </div>
      )}

      <AnimatePresence mode="popLayout" initial={false}>
        {!res ? null : empty ? (
          <motion.div key="empty" className="first-time" initial={{ opacity: 0 }} animate={{ opacity: 1 }}>
            <EmptyPile />
            <div className="first-card">
            <h2>Put your first snap here</h2>
            <p>Add screenshots, photos of bills and receipts, PDFs or notes, and SnapFind will read every word in them. {status.mode === 'accounts' ? 'Nobody else with an account can see them.' : 'They stay on your computer.'}</p>
            <div className="row">
              <button className="main-button" onClick={add}>Add files</button>
              <button className="soft-button" onClick={async () => { await call('/samples', { method: 'POST' }).catch((e) => say(e.message)); changed(); }}>Try with samples</button>
            </div>
            </div>
          </motion.div>
        ) : !searched ? (
          <motion.div key="pile" exit={{ opacity: 0, transition: { duration: 0.2 } }}><Pile snaps={snaps} onOpen={show} /></motion.div>
        ) : snaps.length ? (
          <motion.div key="grid" className="grid" exit={{ opacity: 0 }}>
            {snaps.map((s, i) => <Print key={s.id} snap={s} index={i} onOpen={show} />)}
          </motion.div>
        ) : (
          <motion.div key="none" className="empty" initial={{ opacity: 0 }} animate={{ opacity: 1 }}>
            <h2>No match for that</h2>
            <p>{res.understood.length ? 'Try removing a filter above, or use fewer words.' : 'Try fewer words, or a word you remember seeing in the picture.'}</p>
          </motion.div>
        )}
      </AnimatePresence>

      {!searched && res && !empty && <Desk kinds={res.kinds} total={res.total} />}
      {/* Explains itself to newcomers, then gets out of the way */}
      {!searched && res && (status.demo || res.total < 30) && <Reader />}
    </div>
  );
}
