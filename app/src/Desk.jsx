import { motion } from 'motion/react';
import { ArrowRight } from '@phosphor-icons/react';
import { useApp } from './App.jsx';
import { useLoad } from './useLoad.js';
import CountUp from './CountUp.jsx';
import { KINDS, daysAway, monthName, niceDay, niceName, rupees } from './kinds.js';

const TAPE = ['payments above 500', 'null pointer', 'bills between 1k and 3k', 'code from last week', 'starred tickets', 'wifi password', 'chats in november'];
const TAB_COLOURS = { RECEIPT: '#ffd45c', TICKET: '#ff9a76', CHAT: '#a8dcb5', CODE: '#9cc9f0', NOTE: '#fff0a3', TIMETABLE: '#d9c6f5', OTHER: '#e3e8e4' };

/** Below the pile: paper things on the desk, each made from your own snaps. */
export default function Desk({ kinds, total }) {
  const { version, open } = useApp();
  const { data: money } = useLoad('/money', [version]);
  const { data: dates } = useLoad('/upcoming', [version]);
  const now = new Date();
  const thisMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
  // This month, or the last one with anything in it
  const month = money?.months.find((m) => m.month === thisMonth) ?? money?.months.at(-1);
  const paid = money?.snaps.filter((s) => s.day.startsWith(month?.month)).slice(0, 4);
  const next = dates?.[0];
  const days = next ? daysAway(next.mentionedDate) : 0;
  const date = next && new Date(`${next.mentionedDate}T00:00`);
  const shown = Object.keys(KINDS).filter((k) => kinds[k]);
  const most = Math.max(...shown.map((k) => kinds[k]), 1);

  return (
    <>
      <div className="tape" aria-hidden="true"><div>{[0, 1].map((n) => <span key={n}>{TAPE.map((t) => <b key={t}>{t}</b>)}</span>)}</div></div>

      <section className="desk">
        <h2 className="big">On your desk <em>right now</em></h2>

        {month && (
          <Land className="till" tilt={-2.5}>
            <a href="#/money" className="receipt-paper">
              <span className="receipt-title">{monthName(month.month)}{month.month === thisMonth && ' so far'}</span>
              <strong><CountUp value={Number(month.total)} format={(n) => rupees(Math.round(n))} /></strong>
              {paid.map((s, i) => (
                <motion.span key={s.id} className="receipt-row" initial={{ opacity: 0, x: -14 }} whileInView={{ opacity: 1, x: 0 }} viewport={{ once: true }} transition={{ delay: 0.5 + i * 0.14 }}>
                  <span>{niceName(s.name)}<small>{niceDay(s.day)}</small></span><span>{rupees(s.amount)}</span>
                </motion.span>
              ))}
              <span className="go-link">See all the money <ArrowRight size={18} /></span>
            </a>
          </Land>
        )}

        {next && (
          <Land className="pass" tilt={2}>
            <button onClick={() => open({ id: next.id, list: dates.map((d) => d.id) })}>
              <span className="pass-top"><b className={days === 0 ? 'word' : ''}>{days === 0 ? 'Today' : <CountUp value={days} />}</b>{days === 0 ? '' : days === 1 ? 'day to go' : 'days to go'}</span>
              <span className="pass-body"><b>{niceName(next.name)}</b>{date.toLocaleDateString('en-IN', { weekday: 'long', day: 'numeric', month: 'long' })}</span>
            </button>
          </Land>
        )}

        <Land className="folder" tilt={-1}>
          <h3><CountUp value={total} /> {total === 1 ? 'snap' : 'snaps'} filed away</h3>
          {shown.map((k, i) => {
            const { many, Icon } = KINDS[k];
            return (
              <motion.a key={k} href={`#/library?kind=${k}`} className="tab" style={{ background: TAB_COLOURS[k] }}
                initial={{ width: '42%' }} whileInView={{ width: `${56 + (kinds[k] / most) * 44}%` }} viewport={{ once: true }}
                transition={{ type: 'spring', stiffness: 90, damping: 15, delay: 0.25 + i * 0.07 }} whileHover={{ x: 12 }}>
                <Icon size={21} />{many}<b>{kinds[k]}</b>
              </motion.a>
            );
          })}
        </Land>
      </section>
    </>
  );
}

/** Drops something onto the desk when it scrolls into view. */
function Land({ className, tilt, children }) {
  return (
    <motion.div className={className} initial={{ opacity: 0, y: 90, rotate: tilt * -4 }} whileInView={{ opacity: 1, y: 0, rotate: tilt }}
      viewport={{ once: true, margin: '0px 0px -60px' }} whileHover={{ rotate: 0, y: -6 }} transition={{ type: 'spring', stiffness: 130, damping: 16 }}>
      {children}
    </motion.div>
  );
}
