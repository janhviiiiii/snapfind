import { useEffect } from 'react';

const HINTS = ['payments above 500', 'that null pointer error', 'hostel wifi password', 'bills last month', 'train seat number'];

/** Types example searches into an empty search box, until someone uses it. */
export function useTypedHint(input, resting) {
  useEffect(() => {
    const box = input.current;
    if (!resting || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    let timer;
    let hint = 0;
    let at = 0;
    let erasing = false;
    const step = () => {
      const text = HINTS[hint];
      at += erasing ? -1 : 1;
      box.placeholder = at > 0 ? `${text.slice(0, at)}${at < text.length ? '|' : ''}` : '|';
      let wait = erasing ? 22 : 55 + Math.random() * 50;
      if (!erasing && at === text.length) { erasing = true; wait = 1900; }
      else if (erasing && at <= 0) { erasing = false; hint = (hint + 1) % HINTS.length; wait = 350; }
      timer = setTimeout(step, wait);
    };
    timer = setTimeout(step, 2600);
    return () => { clearTimeout(timer); box.placeholder = 'Any words you remember'; };
  }, [resting, input]);
}
