import { useEffect, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import Logo from '../Logo.jsx';
import Mat from '../Mat.jsx';
import PasswordField from './PasswordField.jsx';
import RecoveryCode from './RecoveryCode.jsx';
import { lookAtDemo, recover, signIn, signUp } from './account.js';
import { useSubmit } from './useSubmit.js';

const WORDS = ['Your', 'snaps,'];

/** The front door when SnapFind has accounts: log in, sign up, or get back in with a recovery code. */
export default function Welcome({ status, onDone }) {
  const [page, setPage] = useState('in'); // in, up or lost
  const [code, setCode] = useState(null);
  const canJoin = status.signUp !== 'closed';
  // The next person here shouldn't see what the last one searched for
  useEffect(() => localStorage.removeItem('recent'), []);

  return (
    <>
      <Mat />
      <div className="welcome">
        <div className="welcome-words">
          <p className="logo"><Logo status={status} /></p>
          <h1 aria-label="Your snaps, only yours">
            {WORDS.map((w, i) => <span key={w} aria-hidden="true"><motion.span initial={{ opacity: 0, y: -50, rotate: i % 2 ? 9 : -9 }} animate={{ opacity: 1, y: 0, rotate: 0 }} transition={{ type: 'spring', stiffness: 240, damping: 14, delay: i * 0.08 }}>{w}</motion.span>{' '}</span>)}
            <motion.em aria-hidden="true" initial={{ opacity: 0, x: 90, rotate: 10 }} animate={{ opacity: 1, x: 0, rotate: 0 }} transition={{ type: 'spring', stiffness: 160, damping: 12, delay: 0.24 }}>only yours</motion.em>
          </h1>
          <p className="lead">Find any screenshot, receipt, photo or PDF by the words inside it. Everyone here has a private library of their own.</p>
          <div className="neat" aria-hidden="true">{[0, 1, 2, 3, 4].map((n) => <i key={n} style={{ '--n': n }} />)}</div>
        </div>
        <motion.div className="panel door" initial={{ opacity: 0, y: 60, rotate: 3 }} animate={{ opacity: 1, y: 0, rotate: 0 }} transition={{ type: 'spring', stiffness: 200, damping: 20, delay: 0.1 }}>
          {!status.safe ? (
            <>
              <h2>This page isn't secure</h2>
              <p>Passwords and private files shouldn't travel unprotected. Open this address with <b>https://</b> at the start. If you run this SnapFind, the README explains how to set that up.</p>
            </>
          ) : code ? (
            <><h2>Keep this code</h2><RecoveryCode code={code} onDone={onDone} /></>
          ) : (
            <>
              {canJoin && page !== 'lost' && (
                <div className="door-tabs" role="group" aria-label="Log in or sign up">
                  {[['in', 'Log in'], ['up', 'Sign up']].map(([p, label]) => (
                    <button key={p} aria-pressed={page === p} onClick={() => setPage(p)}>
                      {page === p && <motion.span className="nav-pill" layoutId="door-pill" transition={{ type: 'spring', stiffness: 380, damping: 26 }} />}
                      <span>{label}</span>
                    </button>
                  ))}
                </div>
              )}
              <AnimatePresence mode="wait" initial={false}>
                <motion.div key={page} initial={{ opacity: 0, x: page === 'in' ? -24 : 24 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, transition: { duration: 0.08 } }}>
                  {page === 'in' && <LogIn onDone={onDone} onLost={() => setPage('lost')} alone={!canJoin} />}
                  {page === 'up' && <SignUp invite={status.signUp === 'invite'} onCode={setCode} />}
                  {page === 'lost' && <Lost onCode={setCode} onBack={() => setPage('in')} />}
                </motion.div>
              </AnimatePresence>
              <TryDemo />
            </>
          )}
        </motion.div>
      </div>
    </>
  );
}

function TryDemo() {
  const [problem, setProblem] = useState('');
  return (
    <div className="try-demo">
      <p>Just looking?</p>
      <button className="soft-button" onClick={() => lookAtDemo(true).catch((e) => setProblem(e.message))}>Try the demo</button>
      {problem && <p className="error" role="alert">{problem}</p>}
    </div>
  );
}

const Email = () => (
  <label className="field">Email<input id="email" name="email" type="email" autoComplete="username" autoCapitalize="none" spellCheck="false" maxLength={254} required /></label>
);

function Finish({ form, label }) {
  return (
    <>
      {form.problem && <p className="error" role="alert">{form.problem}</p>}
      <button className="main-button" disabled={form.busy}>{form.busy ? 'One moment' : label}</button>
    </>
  );
}

function LogIn({ onDone, onLost, alone }) {
  const form = useSubmit(async (f) => { await signIn(f); await onDone(); });
  return (
    <form onSubmit={form.submit}>
      <h2>{alone ? 'Log in' : 'Welcome back'}</h2>
      <Email />
      <PasswordField label="Password" />
      <Finish form={form} label="Log in" />
      <button type="button" className="plain" onClick={onLost}>Forgot your password?</button>
    </form>
  );
}

function SignUp({ invite, onCode }) {
  const form = useSubmit(async (f) => onCode((await signUp(f)).recoveryCode));
  return (
    <form onSubmit={form.submit}>
      <h2>Make your library</h2>
      <label className="field">Name<input id="name" name="name" autoComplete="name" maxLength={60} required /></label>
      <Email />
      <PasswordField label="Password" isNew />
      {invite && <label className="field">Invite code<input id="invite" name="invite" autoComplete="off" autoCapitalize="none" required /><span className="quiet">Ask whoever runs this SnapFind.</span></label>}
      <Finish form={form} label="Sign up" />
    </form>
  );
}

function Lost({ onCode, onBack }) {
  const form = useSubmit(async (f) => onCode((await recover(f)).recoveryCode));
  return (
    <form onSubmit={form.submit}>
      <h2>Get back in</h2>
      <p>Use the recovery code you kept when you signed up. You'll get a new one afterwards, and your other devices will be logged out.</p>
      <Email />
      <label className="field">Recovery code<input id="code" name="code" autoComplete="off" autoCapitalize="characters" spellCheck="false" placeholder="XXXX-XXXX-XXXX-XXXX-XXXX" required /></label>
      <PasswordField label="New password" isNew />
      <Finish form={form} label="Save new password" />
      <button type="button" className="plain" onClick={onBack}>Back to log in</button>
    </form>
  );
}
