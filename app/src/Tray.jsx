import { useState } from 'react';
import { motion } from 'motion/react';
import { FilePdf, Star, Tag, Trash, X } from '@phosphor-icons/react';
import { useApp } from './App.jsx';
import { call, callForFile, isPhoneApp } from './api.js';
import { saveFile } from './kinds.js';

/** What you can do with the snaps you've picked. */
export default function Tray({ picked, snaps, onPickAll, onDone }) {
  const { status, changed, say } = useApp();
  const [tagging, setTagging] = useState(false);
  const [busy, setBusy] = useState(false);
  const [making, setMaking] = useState(0); // how many snaps are going into a PDF right now
  const ids = [...picked];
  const count = `${ids.length} ${ids.length === 1 ? 'snap' : 'snaps'}`;
  const off = busy || !ids.length;

  async function run(work) {
    setBusy(true);
    try {
      await work();
    } catch (e) {
      say(e.message);
    }
    setBusy(false);
  }
  const many = async (body) => {
    await call('/snaps/many', { method: 'POST', body });
    changed();
  };
  const trash = () => run(async () => {
    await many({ ids, changes: { trashed: true } });
    onDone();
    say(`Moved ${count} to trash`, { label: 'Undo', run: () => many({ ids, changes: { trashed: false } }).catch((e) => say(e.message)) });
  });
  const pdf = () => run(async () => {
    // In the order they're shown. Text files have no picture to put on a page.
    const inOrder = snaps.filter((s) => picked.has(s.id));
    const pages = inOrder.filter((s) => s.contentType !== 'text/plain');
    if (!pages.length) return say('Text files have no picture to save. Pick an image or a PDF.');
    setMaking(pages.length);
    try {
      saveFile('snapfind.pdf', 'application/pdf', await callForFile('/pdf', pages.map((s) => s.id)));
    } finally {
      setMaking(0);
    }
    say(pages.length < inOrder.length ? `Saved as a PDF, without ${inOrder.length - pages.length} text ${inOrder.length - pages.length === 1 ? 'file' : 'files'}` : 'Saved as a PDF');
  });

  return (
    <motion.div className="tray" role="toolbar" aria-label="Picked snaps" initial={{ y: 110, opacity: 0 }} animate={{ y: 0, opacity: 1 }} exit={{ y: 110, opacity: 0 }} transition={{ type: 'spring', stiffness: 320, damping: 28 }}>
      {making ? (
        <p className="making" role="status"><span className="reading" aria-hidden="true"><i /></span>Making a PDF of {making} {making === 1 ? 'snap' : 'snaps'}</p>
      ) : tagging ? (
        <form onSubmit={(e) => {
          e.preventDefault();
          const addTag = new FormData(e.currentTarget).get('tag').trim();
          if (addTag) run(async () => { await many({ ids, addTag }); setTagging(false); say(`Tagged ${count}`); });
        }}>
          <input id="tray-tag" name="tag" aria-label={`Tag for ${count}`} placeholder="Tag name" maxLength="40" autoFocus />
          <button className="main-button" disabled={off}>Add tag</button>
          <button type="button" className="round" aria-label="Cancel" onClick={() => setTagging(false)}><X size={20} /></button>
        </form>
      ) : (
        <>
          <b aria-live="polite"><motion.span key={ids.length} initial={{ y: -12, opacity: 0 }} animate={{ y: 0, opacity: 1 }}>{ids.length}</motion.span> picked</b>
          {ids.length < snaps.length && <button className="plain" onClick={onPickAll}>All {snaps.length}</button>}
          {!status.demo && <button className="round" disabled={off} aria-label="Star them" title="Star" onClick={() => run(async () => { await many({ ids, changes: { starred: true } }); say(`Starred ${count}`); })}><Star size={20} /></button>}
          {!status.demo && <button className="round" disabled={off} aria-label="Tag them" title="Tag" onClick={() => setTagging(true)}><Tag size={20} /></button>}
          {!isPhoneApp && !status.demo && <button className="round" disabled={off} aria-label="Save them as one PDF" title="Save as one PDF" onClick={pdf}><FilePdf size={20} /></button>}
          {!status.demo && <button className="round" disabled={off} aria-label="Move them to trash" title="Move to trash" onClick={trash}><Trash size={20} /></button>}
          <button className="round" aria-label="Stop picking" title="Stop picking" onClick={onDone}><X size={20} /></button>
        </>
      )}
    </motion.div>
  );
}
