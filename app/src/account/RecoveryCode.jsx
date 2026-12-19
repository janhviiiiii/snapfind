import { useState } from 'react';
import { motion } from 'motion/react';
import { Copy, DownloadSimple } from '@phosphor-icons/react';

/** Shows the code that gets you back in. The server only keeps a scrambled copy, so this is the one time it can be seen. */
export default function RecoveryCode({ code, onDone }) {
  const [kept, setKept] = useState(false);
  const [note, setNote] = useState('');

  async function copy() {
    try {
      await navigator.clipboard.writeText(code);
      setNote('Copied');
      setKept(true);
    } catch {
      setNote("Couldn't copy it. Write it down instead.");
    }
  }
  function download() {
    const link = document.createElement('a');
    link.href = URL.createObjectURL(new Blob([`SnapFind recovery code for ${location.host}\n\n${code}\n\nIt works once. Keep it somewhere private.\n`], { type: 'text/plain' }));
    link.download = 'snapfind-recovery-code.txt';
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
    setKept(true);
  }

  return (
    <div className="code-card">
      <p>If you forget your password, this code is the only way back in. You won't see it again after this.</p>
      <motion.p className="code" initial={{ rotate: 5, y: -40, opacity: 0 }} animate={{ rotate: -1.2, y: 0, opacity: 1 }} transition={{ type: 'spring', stiffness: 220, damping: 14 }}>{code}</motion.p>
      <div className="row">
        <button type="button" className="soft-button" onClick={copy}><Copy size={18} />Copy</button>
        <button type="button" className="soft-button" onClick={download}><DownloadSimple size={18} />Save as a file</button>
        <span className="quiet" role="status">{note}</span>
      </div>
      <label className="check"><input id="code-kept" type="checkbox" checked={kept} onChange={(e) => setKept(e.target.checked)} />I've kept it somewhere safe</label>
      <button type="button" className="main-button" disabled={!kept} onClick={onDone}>Done</button>
    </div>
  );
}
