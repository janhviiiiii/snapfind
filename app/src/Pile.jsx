import { useEffect, useMemo, useRef, useState } from 'react';
import { motion, useMotionValue, useSpring, useTransform } from 'motion/react';
import { Shuffle } from '@phosphor-icons/react';
import { Picture } from './Print.jsx';
import { KINDS, niceName } from './kinds.js';

// Where each print lands: left %, top %, tilt
const SPOTS = [[2, 10, -7], [19, 2, 4], [36, 14, -3], [53, 3, 6], [70, 12, -5], [85, 4, 8], [10, 42, 5], [28, 48, -6], [45, 40, 3], [62, 47, -4], [79, 41, 6], [0, 60, -4]];
const SPOTS_PHONE = [[1, 2, -6], [35, 0, 4], [65, 5, -4], [8, 34, 5], [40, 36, -5], [66, 38, 5], [0, 62, -3], [34, 66, 4], [66, 64, -5]];
const touch = matchMedia('(pointer: coarse)').matches;

/** Which layout to use. Follows the window if it's resized or the phone is turned. */
function useSpots() {
  const query = '(max-width: 699px)';
  const [small, setSmall] = useState(() => matchMedia(query).matches);
  useEffect(() => {
    const m = matchMedia(query);
    const on = () => setSmall(m.matches);
    m.addEventListener('change', on);
    return () => m.removeEventListener('change', on);
  }, []);
  return small ? SPOTS_PHONE : SPOTS;
}

/** The loose pile on the mat. Prints drift with the cursor, and can be dragged around or tapped open. */
export default function Pile({ snaps, onOpen }) {
  const mat = useRef(null);
  const top = useRef(20);
  const spots = useSpots();
  const [deal, setDeal] = useState(0);
  const x = useMotionValue(0);
  const y = useMotionValue(0);
  const shown = useMemo(() => {
    const list = deal ? [...snaps].sort(() => Math.random() - 0.5) : snaps;
    return list.slice(0, spots.length);
  }, [snaps, deal, spots]);

  function drift(e) {
    if (e.pointerType !== 'mouse') return;
    const b = mat.current.getBoundingClientRect();
    x.set((e.clientX - b.left) / b.width - 0.5);
    y.set((e.clientY - b.top) / b.height - 0.5);
  }

  return (
    <div className="pile-area">
      <div className="pile" ref={mat} onPointerMove={drift} onPointerLeave={() => { x.set(0); y.set(0); }}>
        {shown.map((s, i) => <Loose key={`${s.id}-${deal}`} snap={s} spot={spots[i]} index={i} mat={mat} top={top} x={x} y={y} onOpen={onOpen} />)}
      </div>
      {snaps.length > 3 && (
        <motion.button className="soft-button shuffle" onClick={() => setDeal(deal + 1)} whileTap={{ scale: 0.93 }}>
          <motion.span animate={{ rotate: deal * 360 }}><Shuffle size={18} /></motion.span>Shuffle the pile
        </motion.button>
      )}
    </div>
  );
}

function Loose({ snap, spot: [left, topAt, tilt], index, mat, top, x, y, onOpen }) {
  const dragged = useRef(false);
  const spotRef = useRef(null);
  const depth = 10 + (index % 4) * 11; // nearer prints drift further
  const soft = { stiffness: 90, damping: 18 };
  const dx = useSpring(useTransform(x, (v) => v * -depth), soft);
  const dy = useSpring(useTransform(y, (v) => v * -depth), soft);
  return (
    <motion.div className="spot" ref={spotRef} style={{ left: `${left}%`, top: `${topAt}%`, zIndex: index, x: dx, y: dy }}>
      <div className="bob" style={{ animationDelay: `${index * -0.7}s`, animationDuration: `${5 + (index % 3)}s` }}>
        <motion.button className="loose" aria-label={`Open ${niceName(snap.name)}`}
          // On a phone, up and down has to stay free for scrolling the page
          drag={touch ? 'x' : true} dragConstraints={mat} dragElastic={0.15} dragMomentum={false}
          onPointerDown={() => { dragged.current = false; spotRef.current.style.zIndex = ++top.current; }}
          onDragStart={() => { dragged.current = true; }}
          onClick={() => !dragged.current && onOpen(snap.id)}
          initial={{ opacity: 0, y: -200, rotate: tilt * 5, scale: 1.35 }} animate={{ opacity: 1, y: 0, rotate: tilt, scale: 1 }}
          transition={{ type: 'spring', stiffness: 170, damping: 17, delay: index * 0.05 }}
          whileHover={{ scale: 1.1, rotate: 0, transition: { type: 'spring', stiffness: 400, damping: 18 } }} whileTap={{ scale: 0.96 }} whileDrag={{ scale: 1.14, rotate: 3 }}>
          <Picture snap={snap} />
        </motion.button>
      </div>
    </motion.div>
  );
}

/** Dashed outlines where the first snaps will go. */
export function EmptyPile() {
  const spots = useSpots();
  const icons = Object.values(KINDS);
  return (
    <div className="pile waiting" aria-hidden="true">
      {spots.map(([left, topAt, tilt], i) => {
        const { Icon } = icons[i % icons.length];
        return (
          <div key={i} className="spot" style={{ left: `${left}%`, top: `${topAt}%` }}>
            <div className="bob" style={{ animationDelay: `${i * -0.7}s`, animationDuration: `${5 + (i % 3)}s` }}>
              <motion.div className="loose ghost" initial={{ opacity: 0, scale: 0.7, rotate: 0 }} animate={{ opacity: 1, scale: 1, rotate: tilt }} transition={{ delay: i * 0.05 }}><Icon size={38} /></motion.div>
            </div>
          </div>
        );
      })}
    </div>
  );
}
