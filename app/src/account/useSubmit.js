import { useState } from 'react';

/** Runs a form: one go at a time, with the reason shown if it fails. */
export function useSubmit(work) {
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState('');
  async function submit(e) {
    e.preventDefault();
    if (busy) return;
    const form = Object.fromEntries(new FormData(e.currentTarget));
    setBusy(true);
    setProblem('');
    try {
      await work(form);
    } catch (err) {
      setProblem(err.message);
    }
    setBusy(false);
  }
  return { busy, problem, submit, clear: () => setProblem('') };
}
