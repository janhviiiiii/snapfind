import { ArrowCounterClockwise, Trash } from '@phosphor-icons/react';
import { useState } from 'react';
import { useApp } from '../App.jsx';
import { useLoad } from '../useLoad.js';
import { call } from '../api.js';
import Print from '../Print.jsx';

export default function Tidy() {
  const { version, open, change, trash, say, changed, status } = useApp();
  const { data: groups } = useLoad('/lookalikes', [version]);
  const { data: unfinished } = useLoad('/unfinished', [version]);
  const { data: bin } = useLoad('/search?trashed=true&limit=500', [version]);
  const [sure, setSure] = useState(false);
  const failed = (unfinished ?? []).filter((s) => s.status === 'FAILED');
  const trashed = bin?.snaps ?? [];
  const show = (list) => (id) => open({ id, list: list.map((s) => s.id) });

  async function emptyTrash() {
    try {
      for (const s of trashed) await call(`/snaps/${s.id}`, { method: 'DELETE' });
      say('Trash emptied');
    } catch (e) {
      say(e.message);
    }
    setSure(false);
    changed();
  }

  return (
    <div className="page">
      <h1>{groups?.length || failed.length || trashed.length ? 'A few things to clear' : 'All tidy'}</h1>
      {groups?.length === 0 && !failed.length && !trashed.length && <div className="neat" aria-hidden="true">{[0, 1, 2, 3, 4].map((i) => <i key={i} style={{ '--n': i }} />)}</div>}
      <section>
        <h2>Lookalikes</h2>
        {groups?.length === 0 && <p className="lead">No near-identical pictures. Exact copies are skipped when you add them.</p>}
        {groups?.map((g) => (
          <div key={g[0].id} className="grid">
            {g.map((s, i) => (
              <div key={s.id} className="with-button">
                <Print snap={s} index={i} onOpen={show(g)} />
                <button className="soft-button" disabled={status.demo} onClick={() => trash(s.id)}><Trash size={17} />Trash this one</button>
              </div>
            ))}
          </div>
        ))}
      </section>
      {failed.length > 0 && <section><h2>Couldn't be read</h2><div className="grid">{failed.map((s, i) => <Print key={s.id} snap={s} index={i} onOpen={show(failed)} />)}</div></section>}
      <section>
        <div className="list-head">
          <h2>Trash</h2>
          {trashed.length > 0 && !status.demo && (sure
            ? <><span>Delete {trashed.length} for good? Files in your own folders aren't touched.</span><button className="danger-button" onClick={emptyTrash}>Delete for good</button><button className="plain" onClick={() => setSure(false)}>Keep them</button></>
            : <button className="soft-button" onClick={() => setSure(true)}>Empty trash</button>)}
        </div>
        {trashed.length === 0 && <p className="lead">The trash is empty.</p>}
        <div className="grid">
          {trashed.map((s, i) => (
            <div key={s.id} className="with-button">
              <Print snap={s} index={i} onOpen={show(trashed)} />
              <button className="soft-button" disabled={status.demo} onClick={() => change(s.id, { trashed: false })}><ArrowCounterClockwise size={17} />Put back</button>
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
