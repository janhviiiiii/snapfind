import { KINDS } from './kinds.js';

/** Row of filters, one per kind of snap that's present. */
export default function Kinds({ counts, value, onPick }) {
  const shown = Object.keys(KINDS).filter((k) => counts[k] || k === value);
  if (shown.length < 2 && !value) return null;
  return (
    <div className="kinds" role="group" aria-label="Filter by kind">
      {shown.map((k) => {
        const { many, Icon } = KINDS[k];
        return <button key={k} aria-pressed={value === k} onClick={() => onPick(value === k ? null : k)}><Icon size={17} />{many} <small>{counts[k] ?? 0}</small></button>;
      })}
    </div>
  );
}
