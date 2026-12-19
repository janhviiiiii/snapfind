import { useState } from 'react';
import { motion } from 'motion/react';
import { PencilSimple } from '@phosphor-icons/react';
import { useApp } from './App.jsx';
import { call } from './api.js';
import { rupees } from './kinds.js';

/** How much of the month's budget is gone, marked off on a ruler. */
export default function Budget({ budget, spent, isThisMonth }) {
  const { status, changed, say } = useApp();
  const [editing, setEditing] = useState(false);
  const [problem, setProblem] = useState('');
  const limit = Number(budget ?? 0);

  async function save(amount) {
    try {
      await call('/budget', { method: 'POST', body: { amount } });
      setEditing(false);
      setProblem('');
      say(amount ? 'Budget saved' : 'Budget removed');
      changed();
    } catch (e) {
      setProblem(e.message);
    }
  }

  if (editing) {
    return (
      <form className="budget-form" onSubmit={(e) => { e.preventDefault(); save(Number(new FormData(e.currentTarget).get('amount'))); }}>
        <label htmlFor="budget-amount">The most you want to spend in a month</label>
        <div className="row">
          <input id="budget-amount" name="amount" type="number" inputMode="decimal" min="1" step="0.01" placeholder="5000" defaultValue={limit || ''} required autoFocus />
          <button className="main-button">Save</button>
          {limit > 0 && <button type="button" className="soft-button" onClick={() => save(null)}>Remove</button>}
          <button type="button" className="plain" onClick={() => { setEditing(false); setProblem(''); }}>Cancel</button>
        </div>
        {problem && <p className="error" role="alert">{problem}</p>}
      </form>
    );
  }
  if (!limit) return status.demo ? null : <button className="soft-button budget-start" onClick={() => setEditing(true)}>Set a monthly budget</button>;

  const left = limit - spent;
  const now = new Date();
  const days = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate() - now.getDate() + 1;
  return (
    <div className={`budget ${left < 0 ? 'over' : ''}`}>
      <p>
        <span><b>{left < 0 ? `${rupees(-left)} over` : `${rupees(left)} left`}</b> of your {rupees(limit)} budget</span>
        {!status.demo && <button className="round" aria-label="Change the budget" onClick={() => setEditing(true)}><PencilSimple size={18} /></button>}
      </p>
      <div className="measure" aria-hidden="true">
        <motion.i initial={{ width: 0 }} animate={{ width: `${Math.min(100, (spent / limit) * 100)}%` }} transition={{ type: 'spring', stiffness: 70, damping: 16, delay: 0.2 }} />
      </div>
      {isThisMonth && left > 0 && <p className="quiet">That's about {rupees(Math.floor(left / days))} a day for the {days === 1 ? 'last day' : `${days} days left`} this month.</p>}
    </div>
  );
}
