import { useEffect, useRef } from 'react';
import { motion, useScroll, useSpring, useTransform } from 'motion/react';

/** The cutting mat behind everything: a soft light that follows the cursor, and a ruler that tracks scrolling. */
export default function Mat() {
  const light = useRef(null);
  const { scrollYProgress } = useScroll();
  const smooth = useSpring(scrollYProgress, { stiffness: 220, damping: 34 });
  const top = useTransform(smooth, (v) => `${v * 100}%`);

  // A page that loads more gets taller without scrolling, so ask for the position to be measured again
  useEffect(() => {
    const watch = new ResizeObserver(() => dispatchEvent(new Event('scroll')));
    watch.observe(document.body);
    return () => watch.disconnect();
  }, []);

  useEffect(() => {
    if (!matchMedia('(hover: hover) and (pointer: fine)').matches) return;
    let frame = 0;
    const move = (e) => {
      cancelAnimationFrame(frame);
      frame = requestAnimationFrame(() => {
        light.current.style.transform = `translate(${e.clientX}px, ${e.clientY}px)`;
        light.current.style.opacity = 1;
      });
    };
    addEventListener('pointermove', move, { passive: true });
    return () => { removeEventListener('pointermove', move); cancelAnimationFrame(frame); };
  }, []);

  return (
    <div aria-hidden="true">
      <div className="mat"><i className="light" ref={light} /></div>
      <div className="ruler">
        {Array.from({ length: 11 }, (_, i) => <span key={i}>{i}</span>)}
        <motion.i className="ruler-mark" style={{ top }} />
      </div>
      <motion.i className="scroll-marker" style={{ scaleX: smooth }} />
    </div>
  );
}
