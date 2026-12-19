import { CalendarPlus } from '@phosphor-icons/react';
import { motion } from 'motion/react';
import { useApp } from '../App.jsx';
import { useLoad } from '../useLoad.js';
import { calendarFile, daysAway, niceName, KINDS } from '../kinds.js';
import { Picture } from '../Print.jsx';

export default function Upcoming() {
  const { version, open } = useApp();
  const { data, error } = useLoad('/upcoming', [version]);
  const next = data?.[0];
  const when = (d) => (d === 0 ? 'Today' : d === 1 ? 'Tomorrow' : `In ${d} days`);
  return (
    <div className="page">
      <h1>{next ? <>{niceName(next.name)} <em>{when(daysAway(next.mentionedDate)).toLowerCase()}</em></> : 'Nothing coming up'}</h1>
      <p className="lead">Found from dates written inside your snaps, such as tickets and bookings.</p>
      {error && <p className="error">{error.message}</p>}
      <ul className="stubs">
        {data?.map((s, i) => {
          const d = new Date(`${s.mentionedDate}T00:00`);
          return (
            <motion.li key={s.id} initial={{ opacity: 0, x: -30 }} animate={{ opacity: 1, x: 0 }} transition={{ delay: i * 0.06 }}>
              <button className="stub" onClick={() => open({ id: s.id, list: data.map((x) => x.id) })}>
                <span className="date"><b>{d.getDate()}</b>{d.toLocaleDateString('en-IN', { month: 'short' })}</span>
                <span className="what"><b>{niceName(s.name)}</b>{KINDS[s.kind].one}, {d.toLocaleDateString('en-IN', { weekday: 'long' })}</span>
                <span className="left">{when(daysAway(s.mentionedDate))}</span>
                <Picture snap={s} />
              </button>
              <button className="round" aria-label={`Add ${niceName(s.name)} to your calendar`} title="Add to calendar" onClick={() => calendarFile(s)}><CalendarPlus size={20} /></button>
            </motion.li>
          );
        })}
      </ul>
    </div>
  );
}
