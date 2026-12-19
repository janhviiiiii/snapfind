import { useEffect, useState } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'motion/react';

const START = ['Where', 'did', 'that'];
const THINGS = ['screenshot', 'receipt', 'ticket', 'photo', 'PDF'];

/** Goes once through the things you can look for, then settles. */
export default function Headline({ still }) {
  const [at, setAt] = useState(0);
  const calm = useReducedMotion();
  useEffect(() => {
    if (still || calm || at === THINGS.length) return;
    const timer = setTimeout(() => setAt(at + 1), at === 0 ? 3200 : 1900);
    return () => clearTimeout(timer);
  }, [at, still, calm]);
  const thing = THINGS[at % THINGS.length];

  return (
    <motion.h1 layout="position" className="headline" aria-label="Where did that screenshot, receipt, ticket, photo or PDF go?">
      {START.map((w, i) => (
        <span key={w} aria-hidden="true"><motion.span initial={{ opacity: 0, y: -50, rotate: i % 2 ? 9 : -9 }} animate={{ opacity: 1, y: 0, rotate: 0 }} transition={{ type: 'spring', stiffness: 240, damping: 14, delay: i * 0.07 }}>{w}</motion.span>{' '}</span>
      ))}
      <span className="headline-end" aria-hidden="true">
        <AnimatePresence mode="popLayout">
          <motion.span key={thing} initial={{ opacity: 0, y: -46, rotate: 8 }} animate={{ opacity: 1, y: 0, rotate: 0 }} exit={{ opacity: 0, y: 40, rotate: -6, transition: { duration: 0.18 } }} transition={{ type: 'spring', stiffness: 240, damping: 16, delay: at ? 0 : 0.21 }}>{thing}</motion.span>
        </AnimatePresence>
        {' '}
        <motion.em layout initial={{ opacity: 0, x: 120, rotate: 14 }} animate={{ opacity: 1, x: 0, rotate: 0 }} transition={{ type: 'spring', stiffness: 160, damping: 15, delay: at ? 0 : 0.36 }}>go?</motion.em>
      </span>
    </motion.h1>
  );
}
