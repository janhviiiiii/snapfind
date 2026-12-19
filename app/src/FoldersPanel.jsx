import { useState } from 'react';
import { FolderOpen, X } from '@phosphor-icons/react';
import { useApp } from './App.jsx';
import { useLoad } from './useLoad.js';
import { call } from './api.js';

export default function FoldersPanel() {
  const { say, changed } = useApp();
  const folders = useLoad('/folders');
  const [path, setPath] = useState('');
  const [problem, setProblem] = useState('');

  async function addFolder(e) {
    e.preventDefault();
    setProblem('');
    try {
      await call('/folders', { method: 'POST', body: { path } });
      setPath('');
      folders.reload();
      say('Watching that folder. Its files are being added now.');
      setTimeout(changed, 1500);
    } catch (err) {
      setProblem(err.message);
    }
  }
  async function removeFolder(p) {
    await call(`/folders?path=${encodeURIComponent(p)}`, { method: 'DELETE' }).catch((e) => say(e.message));
    folders.reload();
  }

  return (
    <section className="panel">
      <h2><FolderOpen size={26} />Watched folders</h2>
      <p>Pick a folder, such as the one your computer saves screenshots in. New pictures, PDFs and text files get added on their own, and your originals are never changed. Folders inside it aren't included.</p>
      <ul className="folders">{folders.data?.map((f) => <li key={f}>{f}<button className="round" aria-label={`Stop watching ${f}`} onClick={() => removeFolder(f)}><X size={16} /></button></li>)}</ul>
      <form className="row" onSubmit={addFolder}>
        <input id="folder-path" aria-label="Folder path" placeholder="C:\Users\You\Pictures\Screenshots" value={path} onChange={(e) => setPath(e.target.value)} required />
        <button className="main-button">Watch</button>
      </form>
      {problem && <p className="error" role="alert">{problem}</p>}
    </section>
  );
}
