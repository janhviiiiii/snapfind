import { useCallback, useEffect, useState } from 'react';
import { call } from './api.js';

/** Loads something from the server, and again whenever anything in {@code deps} changes. */
export function useLoad(path, deps = []) {
  const [state, setState] = useState({ data: null, error: null });
  const load = useCallback(() => {
    const stop = new AbortController();
    call(path, { signal: stop.signal })
      .then((data) => setState({ data, error: null }))
      .catch((error) => error.name !== 'AbortError' && setState((s) => ({ ...s, error })));
    return () => stop.abort();
  }, [path, ...deps]);
  useEffect(load, [load]);
  return { ...state, reload: load };
}
