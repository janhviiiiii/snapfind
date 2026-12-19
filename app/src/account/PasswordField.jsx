import { useState } from 'react';
import { Eye, EyeSlash } from '@phosphor-icons/react';

/** {@code isNew} tells password managers to offer a fresh one. */
export default function PasswordField({ label, name = 'password', isNew = false, autoFocus = false }) {
  const [shown, setShown] = useState(false);
  return (
    <div className="field">
      <label htmlFor={`password-${name}`}>{label}</label>
      <div className="secret">
        <input id={`password-${name}`} name={name} type={shown ? 'text' : 'password'} autoComplete={isNew ? 'new-password' : 'current-password'}
          autoCapitalize="none" spellCheck="false" minLength={isNew ? 10 : undefined} maxLength={72} autoFocus={autoFocus} required />
        <button type="button" aria-label={shown ? 'Hide password' : 'Show password'} onClick={() => setShown(!shown)}>{shown ? <EyeSlash size={20} /> : <Eye size={20} />}</button>
      </div>
      {isNew && <p className="quiet">At least 10 characters. A few unrelated words work well.</p>}
    </div>
  );
}
