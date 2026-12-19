import { useState } from 'react';
import { AnimatePresence } from 'motion/react';
import { CheckSquare, Star } from '@phosphor-icons/react';
import { useApp } from '../App.jsx';
import { useLoad } from '../useLoad.js';
import { KINDS, monthName } from '../kinds.js';
import Kinds from '../Kinds.jsx';
import Print from '../Print.jsx';
import Tray from '../Tray.jsx';

export default function Library() {
  const { status, version, open } = useApp();
  const [kind, setKind] = useState(() => {
    const asked = new URLSearchParams(location.hash.split('?')[1]).get('kind');
    return KINDS[asked] ? asked : null;
  });
  const [tag, setTag] = useState('');
  const [starred, setStarred] = useState(false);
  const [limit, setLimit] = useState(60);
  const [picking, setPicking] = useState(null); // a Set of ids while picking several
  const params = new URLSearchParams({ limit, starred });
  if (kind) params.set('kind', kind);
  if (tag) params.set('tag', tag);
  const { data, error } = useLoad(`/search?${params}`, [version]);
  const { data: tags } = useLoad('/tags', [version]);
  const { data: unfinished } = useLoad('/unfinished', [version]);

  const snaps = data?.snaps ?? [];
  const reading = (unfinished ?? []).filter((s) => s.status === 'WAITING');
  const months = Object.entries(Object.groupBy(snaps, (s) => s.takenAt.slice(0, 7)));
  const ids = snaps.map((s) => s.id);
  // Filters can hide something you picked. Only act on what you can see.
  const picked = picking && new Set(ids.filter((id) => picking.has(id)));
  const show = (id) => {
    if (!picking) return open({ id, list: ids });
    const next = new Set(picking);
    if (!next.delete(id)) next.add(id);
    setPicking(next);
  };

  return (
    <div className="page">
      <h1>Everything you've kept</h1>
      <div className="filters">
        <button className="star-filter" aria-pressed={starred} onClick={() => setStarred(!starred)}><Star size={17} weight={starred ? 'fill' : 'regular'} />Starred</button>
        {data && <Kinds counts={data.kinds} value={kind} onPick={setKind} />}
        {tags && Object.keys(tags).length > 0 && (
          <select id="tag-filter" aria-label="Filter by tag" value={tag} onChange={(e) => setTag(e.target.value)}>
            <option value="">Any tag</option>
            {Object.entries(tags).map(([t, n]) => <option key={t} value={t}>{t} ({n})</option>)}
          </select>
        )}
        {!status.demo && snaps.length > 0 && <button className="star-filter" aria-pressed={Boolean(picking)} onClick={() => setPicking(picking ? null : new Set())}><CheckSquare size={17} weight={picking ? 'fill' : 'regular'} />Pick several</button>}
      </div>
      {error && <p className="error">{error.message}</p>}
      {reading.length > 0 && <section><h2>Being read now</h2><div className="grid">{reading.map((s, i) => <Print key={s.id} snap={s} index={i} onOpen={show} />)}</div></section>}
      {months.map(([m, list]) => (
        <section key={m}>
          <h2>{monthName(m)}</h2>
          <div className="grid">{list.map((s, i) => <Print key={s.id} snap={s} index={i} onOpen={show} picked={picked?.has(s.id)} />)}</div>
        </section>
      ))}
      {data && data.total > snaps.length && limit < 500 && <button className="soft-button more" onClick={() => setLimit(Math.min(500, limit + 120))}>Show more</button>}
      {data && !snaps.length && !reading.length && <div className="empty"><h2>Nothing here</h2><p>{kind || tag || starred ? 'No snaps match these filters.' : 'Add some pictures or files and they will show up here by month.'}</p></div>}
      <AnimatePresence>{picking && <Tray picked={picked} snaps={snaps} onPickAll={() => setPicking(new Set(ids))} onDone={() => setPicking(null)} />}</AnimatePresence>
    </div>
  );
}
