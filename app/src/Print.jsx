import { memo, useState } from 'react';
import { motion } from 'motion/react';
import { Check, FileText, LockSimple, Star } from '@phosphor-icons/react';
import { thumbUrl } from './api.js';
import { KINDS, niceDay, niceName, rupees } from './kinds.js';

/** The picture on a snap. Private ones stay blurred. */
export function Picture({ snap }) {
  const [broken, setBroken] = useState(false);
  const [loaded, setLoaded] = useState(false);
  if (snap.status === 'WAITING') return <span className="picture blank"><span className="reading big" aria-hidden="true"><i /></span></span>;
  if (!snap.width || broken) return <span className="picture blank"><FileText size={40} /></span>;
  return (
    <span className={`picture ${snap.sensitive ? 'private' : ''} ${loaded ? 'loaded' : ''}`}>
      <img src={thumbUrl(snap.id)} alt="" loading="lazy" draggable="false" onLoad={() => setLoaded(true)} onError={() => setBroken(true)} />
      {snap.sensitive && <span className="lock"><LockSimple size={18} weight="fill" />Private</span>}
    </span>
  );
}

/** Leans the print towards the cursor, with a glint of light where it points. */
function lean(e) {
  if (e.pointerType !== 'mouse') return;
  const b = e.currentTarget.getBoundingClientRect();
  const x = (e.clientX - b.left) / b.width;
  const y = (e.clientY - b.top) / b.height;
  const s = e.currentTarget.style;
  s.setProperty('--lean-x', `${(0.5 - y) * 13}deg`);
  s.setProperty('--lean-y', `${(x - 0.5) * 13}deg`);
  s.setProperty('--glint', `${x * 100}% ${y * 100}%`);
}
function settle(e) {
  e.currentTarget.style.setProperty('--lean-x', '0deg');
  e.currentTarget.style.setProperty('--lean-y', '0deg');
}

/** A snap as a paper print with a caption. While picking several, {@code picked} is true or false. */
export default memo(function Print({ snap, onOpen, index = 0, picked }) {
  const picking = picked !== undefined;
  const { one, Icon } = KINDS[snap.kind];
  return (
    <motion.button className="print" onClick={() => onOpen(snap.id)} aria-label={`${picking ? 'Pick' : 'Open'} ${niceName(snap.name)}`} aria-pressed={picked} onPointerMove={lean} onPointerLeave={settle}
      initial={{ opacity: 0, y: 60, rotate: index % 2 ? 7 : -7, scale: 0.9 }} whileInView={{ opacity: 1, y: 0, rotate: 0, scale: 1 }} viewport={{ once: true, margin: '80px' }} exit={{ opacity: 0, scale: 0.9 }}
      transition={{ type: 'spring', stiffness: 210, damping: 20, delay: (index % 8) * 0.04 }} whileHover={{ y: -8, transition: { type: 'spring', stiffness: 400, damping: 22 } }} whileTap={{ scale: 0.96 }}>
      <span className="print-paper">
        {picking && <span className="tick" aria-hidden="true">{picked && <Check size={18} weight="bold" />}</span>}
        <Picture snap={snap} />
        <span className="caption">
          <b>{niceName(snap.name)}{snap.starred && <Star size={15} weight="fill" aria-label="Starred" />}</b>
          {snap.status === 'FAILED' ? <span>Couldn't be read</span> : snap.snippet?.length ? (
            <span className="snippet">{snap.snippet.map((p, i) => (p.hit ? <mark key={i}>{p.t} </mark> : `${p.t} `))}</span>
          ) : (
            <span className="facts"><Icon size={16} />{snap.amount != null && snap.kind === 'RECEIPT' ? rupees(snap.amount) : one}, {niceDay(snap.day)}</span>
          )}
        </span>
      </span>
    </motion.button>
  );
});
