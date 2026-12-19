import { useEffect, useState } from 'react';

const read = () => location.hash.replace(/^#\/?/, '') || 'find';

/** The current page, taken from the part of the address after #. */
export function useRoute() {
  const [route, setRoute] = useState(read);
  useEffect(() => {
    const on = () => {
      setRoute(read());
      scrollTo(0, 0);
    };
    addEventListener('hashchange', on);
    return () => removeEventListener('hashchange', on);
  }, []);
  return route;
}
