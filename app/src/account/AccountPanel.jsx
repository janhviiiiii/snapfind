import { useState } from 'react';
import { UserCircle } from '@phosphor-icons/react';
import { useApp } from '../App.jsx';
import { useLoad } from '../useLoad.js';
import PasswordField from './PasswordField.jsx';
import RecoveryCode from './RecoveryCode.jsx';
import { changePassword, deleteAccount, newRecoveryCode, signOut, signOutEverywhere } from './account.js';
import { useSubmit } from './useSubmit.js';

const size = (bytes) => (bytes < 1024 * 1024 ? `${Math.ceil(bytes / 1024)} KB` : `${(bytes / 1024 / 1024).toFixed(1).replace('.0', '')} MB`);

/** Who's logged in, how much space is left, and everything to do with the account itself. */
export default function AccountPanel() {
  const { say, version } = useApp();
  const { data: me, error, reload } = useLoad('/account', [version]);
  const [doing, setDoing] = useState(null); // password, code or delete
  const [code, setCode] = useState(null);
  const close = () => { setDoing(null); setCode(null); };
  const leave = (how) => how().catch((e) => say(e.message));

  if (!me) return error ? <section className="panel"><p className="error" role="alert">{error.message}</p></section> : null;
  return (
    <section className="panel" id="account">
      <h2><UserCircle size={26} />Your account</h2>
      <div className="who"><span className="initial big-initial" aria-hidden="true">{[...me.name][0]}</span><p><b>{me.name}</b><br />{me.email}</p></div>
      <div className="budget">
        <p><span><b>{size(me.used)}</b> of {size(me.space)} used by {me.snaps} {me.snaps === 1 ? 'snap' : 'snaps'}</span></p>
        <div className="measure" aria-hidden="true"><i style={{ width: `${Math.min(100, (me.used / me.space) * 100)}%` }} /></div>
        <p className="quiet">Logged in on {me.devices} {me.devices === 1 ? 'device' : 'devices'}. You can store up to {me.maxSnaps.toLocaleString('en-IN')} files.</p>
      </div>

      {!doing && (
        <>
          <div className="row">
            <button className="soft-button" onClick={() => leave(signOut)}>Log out</button>
            {me.devices > 1 && <button className="soft-button" onClick={() => leave(signOutEverywhere)}>Log out everywhere</button>}
            <button className="soft-button" onClick={() => setDoing('password')}>Change password</button>
            <button className="soft-button" onClick={() => setDoing('code')}>New recovery code</button>
          </div>
          <button className="plain" onClick={() => setDoing('delete')}>Delete account</button>
        </>
      )}
      {doing === 'password' && <NewPassword onCancel={close} onDone={() => { close(); reload(); say('Password changed. Your other devices were logged out.'); }} />}
      {doing === 'code' && (code ? <RecoveryCode code={code} onDone={close} /> : (
        <Confirm label="Make a new code" onCancel={close} work={async (password) => setCode((await newRecoveryCode(password)).recoveryCode)}>
          The new code replaces the old one.
        </Confirm>
      ))}
      {doing === 'delete' && (
        <Confirm label="Delete everything" danger onCancel={close} work={deleteAccount}>
          This deletes your account and {me.snaps === 1 ? 'your snap' : `all ${me.snaps} of your snaps`} from this server, for good. Save a backup first if you might want them.
        </Confirm>
      )}
    </section>
  );
}

function NewPassword({ onDone, onCancel }) {
  const form = useSubmit(async (f) => { await changePassword(f.current, f.next); onDone(); });
  return (
    <form className="account-form" onSubmit={form.submit}>
      <PasswordField label="Current password" name="current" autoFocus />
      <PasswordField label="New password" name="next" isNew />
      {form.problem && <p className="error" role="alert">{form.problem}</p>}
      <div className="row"><button className="main-button" disabled={form.busy}>{form.busy ? 'One moment' : 'Change password'}</button><button type="button" className="plain" onClick={onCancel}>Cancel</button></div>
    </form>
  );
}

/** Asks for the password again, in case someone else is sitting at your unlocked computer. */
function Confirm({ children, label, danger, work, onCancel }) {
  const form = useSubmit((f) => work(f.password));
  return (
    <form className="account-form" onSubmit={form.submit}>
      <p>{children}</p>
      <PasswordField label="Your password" autoFocus />
      {form.problem && <p className="error" role="alert">{form.problem}</p>}
      <div className="row"><button className={danger ? 'danger-button' : 'main-button'} disabled={form.busy}>{form.busy ? 'One moment' : label}</button><button type="button" className="plain" onClick={onCancel}>Cancel</button></div>
    </form>
  );
}
