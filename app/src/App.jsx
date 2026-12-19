import { createContext, useCallback, useContext, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import { Broom, CalendarDots, Coins, GearSix, Images, MagnifyingGlass, Moon, Plus, Sun } from '@phosphor-icons/react';
import { call, getStatus, hosted, isPhoneApp } from './api.js';
import { useRoute } from './useRoute.js';
import { onShared } from './shared.js';
import { spreadTheme } from './spreadTheme.js';
import AddSheet from './AddSheet.jsx';
import Connect from './Connect.jsx';
import LibrarySwitch from './account/LibrarySwitch.jsx';
import Welcome from './account/Welcome.jsx';
import Logo from './Logo.jsx';
import Mat from './Mat.jsx';
import Viewer from './Viewer.jsx';
import Find from './pages/Find.jsx';
import Library from './pages/Library.jsx';
import Money from './pages/Money.jsx';
import Upcoming from './pages/Upcoming.jsx';
import Tidy from './pages/Tidy.jsx';
import Settings from './pages/Settings.jsx';

const WAKING = 5 * 60_000; // how long a sleeping server gets to wake up

const AppContext = createContext(null);
export const useApp = () => useContext(AppContext);

const PAGES = [
  ['find', 'Find', MagnifyingGlass, Find],
  ['library', 'Library', Images, Library],
  ['money', 'Money', Coins, Money],
  ['upcoming', 'Dates', CalendarDots, Upcoming],
  ['tidy', 'Tidy up', Broom, Tidy],
  ['settings', 'Settings', GearSix, Settings],
];

export default function App() {
  const route = useRoute();
  const lastAt = useRef(0);
  const [status, setStatus] = useState(null);
  const [problem, setProblem] = useState(null);
  const [version, setVersion] = useState(0); // goes up whenever snaps change, so pages reload
  const [toasts, setToasts] = useState([]);
  const [open, setOpen] = useState(null); // { id, list, query }
  const [adding, setAdding] = useState(false);
  const [progress, setProgress] = useState(null);
  const [dragging, setDragging] = useState(false);
  const [theme, setTheme] = useState(() => localStorage.getItem('theme') ?? (matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark'));

  useLayoutEffect(() => {
    document.documentElement.dataset.theme = theme;
    document.querySelector('meta[name=theme-color]').content = theme === 'light' ? '#f3f6f1' : '#0d4032';
  }, [theme]);

  const say = useCallback((text, action) => {
    const id = Math.random();
    setToasts((t) => [...t.slice(-2), { id, text, action }]);
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), action ? 7000 : 4000);
  }, []);

  const changed = useCallback(() => setVersion((v) => v + 1), []);

  const opened = useRef(Date.now());
  const seen = useRef(false);
  const check = useCallback(async () => {
    try {
      setStatus(await getStatus());
      seen.current = true;
      setProblem(null);
    } catch (e) {
      if (hosted && !seen.current && (!e.status || e.status >= 500) && Date.now() - opened.current < WAKING) setTimeout(check, 4000);
      else setProblem(e.message);
    }
  }, []);
  useEffect(() => { check(); }, [check, version]);
  // The login ran out, or was ended from another device
  useEffect(() => {
    addEventListener('snapfind:locked', check);
    return () => removeEventListener('snapfind:locked', check);
  }, [check]);

  // While files are being read, look again every second or so
  useEffect(() => { lastAt.current = PAGES.findIndex(([p]) => p === route.split('?')[0]); }, [route]);

  const waiting = status?.waiting ?? 0;
  const before = useRef(0);
  useEffect(() => {
    if (before.current !== waiting) changed();
    if (before.current > 0 && waiting === 0) say('All read and ready to search');
    before.current = waiting;
    if (!waiting) return;
    const timer = setInterval(check, 1200);
    return () => clearInterval(timer);
  }, [waiting, check, changed, say]);

  const upload = useCallback(async (list) => {
    const files = [...list];
    if (!files.length) return;
    setAdding(false);
    const count = { ADDED: 0, DUPLICATE: 0, REJECTED: 0 };
    let last = '';
    for (let i = 0; i < files.length; i += 4) {
      setProgress({ done: i, total: files.length });
      const body = new FormData();
      const group = files.slice(i, i + 4);
      for (const f of group) {
        body.append('files', f, f.name || 'Pasted image.png');
        body.append('taken', f.lastModified || Date.now());
      }
      try {
        for (const r of await call('/snaps', { method: 'POST', body })) {
          count[r.outcome]++;
          if (r.problem) last = r.problem;
        }
      } catch (e) {
        count.REJECTED += group.length;
        last = e.message;
      }
    }
    setProgress(null);
    say([count.ADDED && `Added ${count.ADDED}. Reading now.`, count.DUPLICATE && `${count.DUPLICATE} already here.`,
      count.REJECTED && `Couldn't add ${count.REJECTED}: ${last}.`].filter(Boolean).join(' '));
    changed();
  }, [changed, say]);

  const ready = status?.allowed;
  const canAdd = ready && !status.demo;
  useEffect(() => (canAdd ? onShared(upload, say) : undefined), [canAdd, upload, say]);
  useEffect(() => {
    if (!canAdd) return;
    let depth = 0;
    const hasFiles = (e) => e.dataTransfer?.types.includes('Files');
    const on = {
      dragenter: (e) => { if (hasFiles(e)) { depth++; setDragging(true); } },
      dragleave: (e) => { if (hasFiles(e) && --depth <= 0) setDragging(false); },
      dragover: (e) => { if (hasFiles(e)) e.preventDefault(); },
      drop: (e) => {
        if (!hasFiles(e)) return;
        e.preventDefault();
        depth = 0;
        setDragging(false);
        upload(e.dataTransfer.files);
      },
      paste: (e) => { if (e.clipboardData.files.length) { e.preventDefault(); upload(e.clipboardData.files); } },
    };
    Object.entries(on).forEach(([k, f]) => addEventListener(k, f));
    return () => Object.entries(on).forEach(([k, f]) => removeEventListener(k, f));
  }, [canAdd, upload]);

  /** Saves a change to a snap and tells every page. */
  const change = useCallback(async (id, changes) => {
    try {
      const card = await call(`/snaps/${id}`, { method: 'PATCH', body: changes });
      changed();
      return card;
    } catch (e) {
      say(e.message);
      return null;
    }
  }, [changed, say]);

  const trash = useCallback(async (id) => {
    if (await change(id, { trashed: true })) say('Moved to trash', { label: 'Undo', run: () => change(id, { trashed: false }) });
  }, [change, say]);

  if (!status && !problem) return <><div className="mat" /><p className="waking">{hosted ? 'Waking the server up. It sleeps when nobody is here, so this can take a minute or two.' : 'Waking up. This can take a minute.'}</p></>;
  if (!ready && status?.mode === 'accounts' && !isPhoneApp) return <Welcome status={status} onDone={check} />;
  if (!ready) return <Connect status={status} problem={problem} onDone={check} />;

  const at = Math.max(0, PAGES.findIndex(([p]) => p === route.split('?')[0]));
  const [id, , , Page] = PAGES[at];
  const side = at >= lastAt.current ? 1 : -1;
  const app = { status, version, changed, change, trash, say, upload, open: setOpen, add: () => setAdding(true), theme, setTheme, check };

  return (
    <AppContext value={app}>
      <Mat />
      <header className="top">
        <a className="logo" href="#/find"><Logo status={status} /></a>
        <nav className="nav" aria-label="Main">
          {PAGES.map(([p, label, Icon]) => (
            <a key={p} href={`#/${p}`} aria-current={p === id ? 'page' : undefined}>
              {p === id && <motion.span className="nav-pill" layoutId="nav-pill" transition={{ type: 'spring', stiffness: 380, damping: 26 }} />}
              <Icon size={20} weight={p === id ? 'fill' : 'regular'} /><span>{label}</span>
            </a>
          ))}
        </nav>
        <div className="top-end">
          <button className="round" aria-label={theme === 'dark' ? 'Use light colours' : 'Use dark colours'}
            onClick={(e) => {
              const next = theme === 'dark' ? 'light' : 'dark';
              localStorage.setItem('theme', next);
              spreadTheme(e.currentTarget, () => setTheme(next));
            }}>
            {theme === 'dark' ? <Sun size={20} /> : <Moon size={20} />}
          </button>
          {status.name && !status.demo && <a className="round initial" href="#/settings" aria-label={`Your account, ${status.name}`} title={status.name}>{[...status.name][0]}</a>}
          {canAdd && <button className="main-button" onClick={() => setAdding(true)}><Plus size={18} weight="bold" />Add</button>}
        </div>
      </header>

      {status.mode === 'accounts' ? <LibrarySwitch status={status} say={say} /> : status.demo && <p className="demo-note">You're looking at a demo with made-up pictures. Search anything. Changes are turned off.</p>}

      <main>
        <AnimatePresence mode="wait" initial={false}>
          <motion.div key={id} initial={{ opacity: 0, x: side * 46 }} animate={{ opacity: 1, x: 0, transitionEnd: { transform: 'none' } }} exit={{ opacity: 0, transition: { duration: 0.1 } }} transition={{ type: 'spring', stiffness: 300, damping: 30 }}>
            <Page />
          </motion.div>
        </AnimatePresence>
      </main>

      {adding && <AddSheet onClose={() => setAdding(false)} />}
      {open && <Viewer {...open} onMove={(next) => setOpen({ ...open, id: next })} onClose={() => setOpen(null)} />}

      <AnimatePresence>
        {dragging && (
          <motion.div className="drop" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
            <motion.p initial={{ scale: 0.8, rotate: -4 }} animate={{ scale: 1, rotate: -2 }}>Drop them anywhere</motion.p>
          </motion.div>
        )}
      </AnimatePresence>

      <div className="toasts" role="status">
        <AnimatePresence>
          {(progress || waiting > 0) && (
            <motion.div className="toast" key="work" layout initial={{ y: 40, opacity: 0 }} animate={{ y: 0, opacity: 1 }} exit={{ y: 40, opacity: 0 }}>
              <span className="reading" aria-hidden="true"><i /></span>
              {progress ? `Adding ${progress.done + 1} of ${progress.total}` : `Reading ${waiting} ${waiting === 1 ? 'file' : 'files'}`}
            </motion.div>
          )}
          {toasts.map((t) => (
            <motion.div className="toast" key={t.id} layout initial={{ y: 40, opacity: 0 }} animate={{ y: 0, opacity: 1 }} exit={{ y: 40, opacity: 0 }}>
              {t.text}
              {t.action && <button onClick={() => { t.action.run(); setToasts((all) => all.filter((x) => x.id !== t.id)); }}>{t.action.label}</button>}
            </motion.div>
          ))}
        </AnimatePresence>
      </div>
    </AppContext>
  );
}
