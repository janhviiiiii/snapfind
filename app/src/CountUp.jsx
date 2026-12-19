import { useEffect, useRef } from 'react';
import { animate, useInView, useReducedMotion } from 'motion/react';

/** A number that runs up to its value the first time it's seen, and glides when it changes. */
export default function CountUp({ value, format = (n) => Math.round(n).toLocaleString('en-IN') }) {
  const ref = useRef(null);
  const from = useRef(0);
  const seen = useInView(ref, { once: true });
  const calm = useReducedMotion();
  useEffect(() => {
    const el = ref.current;
    if (!seen) return;
    if (calm) { el.textContent = format(value); return; }
    const run = animate(from.current, value, {
      duration: 0.9, ease: [0.16, 1, 0.3, 1],
      onUpdate: (v) => { from.current = v; el.textContent = format(v); },
      onComplete: () => { el.textContent = format(value); },
    });
    return () => run.stop();
  }, [value, seen, calm]);
  return <span ref={ref}>{format(value)}</span>;
}
