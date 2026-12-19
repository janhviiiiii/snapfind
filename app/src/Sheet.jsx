import { useEffect, useRef } from 'react';

/** A pop-up window. Uses the browser's own dialog, which handles focus, Escape and the back layer. */
export default function Sheet({ className = '', label, onClose, children }) {
  const ref = useRef(null);
  useEffect(() => {
    const d = ref.current;
    if (!d.open) d.showModal();
    document.documentElement.classList.add('still');
    return () => {
      document.documentElement.classList.remove('still');
      d.close();
    };
  }, []);
  return (
    <dialog ref={ref} className={`sheet ${className}`} aria-label={label}
      onCancel={(e) => { if (e.target === ref.current) { e.preventDefault(); onClose(); } }}
      onClick={(e) => e.target === ref.current && onClose()}>
      {children}
    </dialog>
  );
}
