import { useRef, useState } from 'react';
import { motion, useMotionValueEvent, useScroll, useTransform } from 'motion/react';
import { CalendarDots, Coins, MapPin, Ticket } from '@phosphor-icons/react';

// Each line of the sample, and what SnapFind takes from it once the scanner passes
const LINES = [
  { text: 'Mumbai to Goa', size: 'xl', Icon: MapPin, found: 'Words you can search: Mumbai, Goa' },
  { text: 'Coach S4, seat 31', Icon: Ticket, found: "It's a ticket" },
  { text: '27 December', size: 'l', Icon: CalendarDots, found: 'Goes on your dates page' },
  { text: 'Total paid ₹1,240', size: 'l', Icon: Coins, found: 'Amount: ₹1,240' },
];

/** Scroll to run a scanner down a sample ticket and watch what comes out. */
export default function Reader() {
  const ref = useRef(null);
  const [read, setRead] = useState(0);
  const { scrollYProgress } = useScroll({ target: ref, offset: ['start 0.35', 'end end'] });
  const line = useTransform(scrollYProgress, [0, 0.85], ['0%', '100%']);
  useMotionValueEvent(scrollYProgress, 'change', (v) => setRead(Math.max(0, Math.min(LINES.length, Math.floor((v / 0.85) * (LINES.length + 0.6))))));
  return (
    <section className="reader" ref={ref}>
      <div className="reader-view">
        <h2 className="big">It reads, <em>so you don't scroll</em></h2>
        <div className="reader-pair">
          <div className="sample">
            <span className="sample-head">Sample ticket</span>
            {LINES.map((l, i) => <p key={l.text} className={`${l.size ?? ''} ${i < read ? 'read' : ''}`}><span>{l.text}</span></p>)}
            <motion.i className="scan" style={{ top: line }} />
          </div>
          <ul>
            {LINES.map(({ Icon, found }, i) => (
              <motion.li key={found} initial={false} animate={i < read ? { opacity: 1, x: 0, rotate: 0, scale: 1 } : { opacity: 0.16, x: -46, rotate: -5, scale: 0.92 }}>
                <Icon size={26} weight="fill" />{found}
              </motion.li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  );
}
