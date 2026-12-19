import { useState } from 'react';
import { motion } from 'motion/react';
import { lookAtDemo } from './account.js';

/** Flips between your own library and the demo. Visitors without an account get a way to the login page instead. */
export default function LibrarySwitch({ status, say }) {
  const [demo, setDemo] = useState(status.demo); // moves straight away, before the page starts afresh
  const pick = (on) => {
    if (on === demo) return;
    setDemo(on);
    lookAtDemo(on).catch((e) => { setDemo(!on); say(e.message); });
  };
  return (
    <div className="library-switch">
      <div className="door-tabs" role="group" aria-label="Which library to show">
        {[[false, status.signedIn ? 'My library' : 'Log in or sign up'], [true, 'Demo']].map(([on, label]) => (
          <button key={label} aria-pressed={demo === on} onClick={() => pick(on)}>
            {demo === on && <motion.span className="nav-pill" layoutId="library-pill" transition={{ type: 'spring', stiffness: 380, damping: 26 }} />}
            <span>{label}</span>
          </button>
        ))}
      </div>
      {status.demo && <p>Made-up pictures to try things on. Search anything. Changes are turned off here.</p>}
    </div>
  );
}
