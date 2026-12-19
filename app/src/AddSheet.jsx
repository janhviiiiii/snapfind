import { Camera, FolderOpen, Images, X } from '@phosphor-icons/react';
import Sheet from './Sheet.jsx';
import { useApp } from './App.jsx';

const TYPES = 'image/png,image/jpeg,image/webp,image/gif,image/bmp,application/pdf,.txt,.md';
const touch = matchMedia('(pointer: coarse)').matches;

export default function AddSheet({ onClose }) {
  const { upload, status } = useApp();
  const pick = (e) => upload(e.target.files);
  return (
    <Sheet className="small" label="Add files" onClose={onClose}>
      <div className="sheet-head"><h2>Add to SnapFind</h2><button className="round" aria-label="Close" onClick={onClose}><X size={20} /></button></div>
      <label className="choice">
        <Images size={30} /><span><b>Choose files</b>Screenshots, photos, PDFs or text, up to 25 MB each</span>
        <input id="pick-files" type="file" multiple accept={TYPES} onChange={pick} />
      </label>
      {touch && (
        <label className="choice">
          <Camera size={30} /><span><b>Take a photo</b>Good for paper bills and whiteboards</span>
          <input id="pick-photo" type="file" accept="image/*" capture="environment" onChange={pick} />
        </label>
      )}
      {status.thisComputer && (
        <a className="choice" href="#/settings" onClick={onClose}>
          <FolderOpen size={30} /><span><b>Watch a folder</b>New pictures and PDFs get added on their own</span>
        </a>
      )}
      {!touch && <p className="quiet">You can also drop files anywhere on the page, or paste a screenshot with Ctrl+V.</p>}
    </Sheet>
  );
}
