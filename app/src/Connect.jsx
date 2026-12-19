import { useState } from 'react';
import { call, getStatus, hosted, isPhoneApp, server } from './api.js';

/** Shown when the server can't be reached, or wants a PIN. */
export default function Connect({ status, problem, onDone }) {
  const [address, setAddress] = useState(server.url);
  const [pin, setPin] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const needsPin = status && status.pinSet && !status.allowed;

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      if (needsPin) server.token = (await call('/login', { method: 'POST', body: { pin } })).token;
      else {
        const text = address.trim().replace(/\/+$/, '');
        server.url = !text || /^https?:\/\//.test(text) ? text : `http://${text}`;
        await getStatus();
      }
      await onDone();
    } catch (err) {
      setError(err.message);
    }
    setBusy(false);
  }

  return (
    <div className="connect">
      <div className="mat" aria-hidden="true" />
      <form className="panel" onSubmit={submit}>
        <img src="/icon.svg" alt="" width="72" height="72" />
        {needsPin ? (
          <>
            <h1>Enter your PIN</h1>
            <p>It's shown on your computer, in the window where SnapFind is running.</p>
            <label>PIN<input id="pin" inputMode="numeric" autoComplete="one-time-code" value={pin} onChange={(e) => setPin(e.target.value)} autoFocus required /></label>
          </>
        ) : status?.mode === 'accounts' ? (
          <>
            <h1>Open it in your browser</h1>
            <p>This SnapFind has accounts, which work in your phone's browser instead of this app. Open <b>{server.url}</b> there, then choose "Add to Home Screen".</p>
          </>
        ) : status ? (
          <>
            <h1>Phone access is off</h1>
            <p>On your computer, close SnapFind and start it again with <code>start.ps1 -Phone</code>. Then come back here.</p>
          </>
        ) : hosted ? (
          <>
            <h1>The server didn't wake up</h1>
            <p>It may be busy or restarting. Nothing is lost. Wait a minute, then try again.</p>
          </>
        ) : (
          <>
            <h1>{isPhoneApp ? 'Connect to your computer' : "SnapFind isn't running"}</h1>
            <p>{isPhoneApp
              ? 'On your computer, start SnapFind with start.ps1 -Phone. Then type the address it shows. Both need to be on the same Wi-Fi.'
              : 'Start it on your computer, then try again.'}</p>
            <label>Address<input id="address" inputMode="url" autoCapitalize="none" placeholder="192.168.1.5:8080" value={address} onChange={(e) => setAddress(e.target.value)} /></label>
          </>
        )}
        {(error || (problem && !isPhoneApp)) && <p className="error" role="alert">{error || problem}</p>}
        <button className="main-button" disabled={busy}>{busy ? 'One moment' : needsPin ? 'Unlock' : status || hosted ? 'Try again' : 'Connect'}</button>
        {(needsPin || status) && isPhoneApp && <button type="button" className="plain" onClick={() => { server.url = ''; location.reload(); }}>Use a different address</button>}
      </form>
    </div>
  );
}
