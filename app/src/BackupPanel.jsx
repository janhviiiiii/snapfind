import { useState } from 'react';
import { DownloadSimple, UploadSimple, Vault } from '@phosphor-icons/react';
import { useApp } from './App.jsx';
import { backupUrl, call } from './api.js';

export default function BackupPanel() {
  const { changed, say } = useApp();
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState('');

  async function restore(e) {
    const file = e.target.files[0];
    e.target.value = '';
    if (!file) return;
    setBusy(true);
    setProblem('');
    try {
      const { added, already } = await call('/restore', { method: 'POST', body: file });
      say(added ? `Brought back ${added} ${added === 1 ? 'snap' : 'snaps'}` : already ? "Everything in that backup is already here" : 'That backup is empty');
    } catch (err) {
      setProblem(err.message);
    }
    changed();
    setBusy(false);
  }

  return (
    <section className="panel">
      <h2><Vault size={26} />Backup</h2>
      <p>One file with every snap, tag, note and amount. Keep it on a USB drive or another computer. It isn't locked, so anyone who has it can open your snaps.</p>
      <p>Restoring adds what's missing. It never replaces or removes what's already here.</p>
      <div className="row">
        <a className="main-button" href={backupUrl()} download><DownloadSimple size={18} />Save a backup</a>
        <label className={`soft-button file-button ${busy ? 'busy' : ''}`}><UploadSimple size={18} />{busy ? 'Restoring' : 'Restore from a backup'}
          <input id="restore-file" type="file" accept=".zip,application/zip" disabled={busy} onChange={restore} />
        </label>
      </div>
      {problem && <p className="error" role="alert">{problem}</p>}
    </section>
  );
}
