import { flushSync } from 'react-dom';

/** Switches theme with the new colours spreading out in a circle from the button that was pressed. */
export function spreadTheme(button, switchTheme) {
  const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (!document.startViewTransition || calm) {
    switchTheme();
    return;
  }
  const b = button.getBoundingClientRect();
  const x = b.left + b.width / 2;
  const y = b.top + b.height / 2;
  const reach = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y)); // to the furthest corner
  const root = document.documentElement;
  root.classList.add('spreading');
  const change = document.startViewTransition(() => flushSync(switchTheme));
  change.ready
    .then(() => root.animate(
      { clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${reach}px at ${x}px ${y}px)`] },
      { duration: 480, easing: 'cubic-bezier(0.4, 0, 0.2, 1)', pseudoElement: '::view-transition-new(root)' },
    ))
    .catch(() => {}); // skipped, for example because the tab was hidden. The theme still changes.
  change.finished.finally(() => root.classList.remove('spreading'));
}
