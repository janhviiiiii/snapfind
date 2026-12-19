import { useState } from 'react';
import { DownloadSimple } from '@phosphor-icons/react';
import { motion } from 'motion/react';
import { useApp } from '../App.jsx';
import { useLoad } from '../useLoad.js';
import { monthName, niceDay, niceName, rupees, saveFile } from '../kinds.js';
import Budget from '../Budget.jsx';
import CountUp from '../CountUp.jsx';
import { Picture } from '../Print.jsx';

/** The last {@code count} months ending now, including ones with no spending. */
function lastMonths(count) {
  const now = new Date();
  return Array.from({ length: count }, (_, i) => {
    const d = new Date(now.getFullYear(), now.getMonth() - (count - 1 - i), 1);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  });
}

function saveSheet(snaps) {
  // A leading = + - or @ would run as a formula in Excel, so those get a quote in front
  const cell = (v) => `"${String(v).replace(/^([=+\-@\t])/, "'$1").replaceAll('"', '""')}"`;
  const rows = [['Date', 'Name', 'Amount'], ...snaps.map((s) => [s.day, niceName(s.name), s.amount])];
  saveFile('snapfind-money.csv', 'text/csv', `\ufeff${rows.map((r) => r.map(cell).join(',')).join('\r\n')}`);
}

export default function Money() {
  const { version, open } = useApp();
  const { data, error } = useLoad('/money', [version]);
  const [picked, setPicked] = useState(null);
  if (error) return <div className="page"><p className="error">{error.message}</p></div>;
  if (!data) return <div className="page" />;

  const months = lastMonths(6).map((m) => ({ month: m, total: 0, count: 0, ...data.months.find((x) => x.month === m) }));
  const now = months.at(-1).month;
  const chosen = months.find((m) => m.month === (picked ?? now));
  const most = Math.max(...months.map((m) => Number(m.total)), 1);
  const list = picked ? data.snaps.filter((s) => s.day.startsWith(picked)) : data.snaps;

  return (
    <div className="page">
      <h1><CountUp value={Number(chosen.total)} format={(n) => rupees(Math.round(n * 100) / 100)} /> <em>in {monthName(chosen.month)}</em></h1>
      <p className="lead">Added up from {chosen.count} {chosen.count === 1 ? 'receipt' : 'receipts'}. If SnapFind misread an amount, open the receipt and correct it.</p>
      <Budget budget={data.budget} spent={Number(chosen.total)} isThisMonth={chosen.month === now} />

      <div className="bars" role="group" aria-label="Receipts by month. Pick a month to see only its receipts.">
        {months.map((m, i) => (
          <button key={m.month} aria-pressed={picked === m.month} className={m.month === chosen.month ? 'on' : ''} onClick={() => setPicked(picked === m.month ? null : m.month)}
            aria-label={`${monthName(m.month)}: ${rupees(m.total)}`}>
            <span className="track"><motion.i initial={{ height: 0 }} animate={{ height: `${(m.total / most) * 100}%` }} transition={{ type: 'spring', stiffness: 120, damping: 18, delay: i * 0.05 }}><b>{rupees(Math.round(m.total))}</b></motion.i></span>
            {monthName(m.month, 'short')}
          </button>
        ))}
      </div>

      <div className="list-head">
        <h2>{picked ? monthName(picked) : 'All receipts'}</h2>
        {picked && <button className="plain" onClick={() => setPicked(null)}>Show all</button>}
        {list.length > 0 && <button className="soft-button" onClick={() => saveSheet(list)}><DownloadSimple size={18} />Save for Excel</button>}
      </div>
      <ul className="receipts">
        {list.map((s, i) => (
          <motion.li key={s.id} layout initial={{ opacity: 0, x: -40 }} whileInView={{ opacity: 1, x: 0 }} viewport={{ once: true }} transition={{ delay: Math.min(i, 8) * 0.05 }}><button onClick={() => open({ id: s.id, list: list.map((x) => x.id) })}>
            <Picture snap={s} /><span><b>{niceName(s.name)}</b>{niceDay(s.day)}</span><strong>{rupees(s.amount)}</strong>
          </button></motion.li>
        ))}
      </ul>
      {!list.length && <div className="empty"><h2>No receipts here</h2><p>Payment screenshots, photos of paper bills, and PDF invoices are added up on their own.</p></div>}
    </div>
  );
}
