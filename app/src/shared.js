import { registerPlugin } from '@capacitor/core';
import { isPhoneApp } from './api.js';

const Shared = isPhoneApp && window.Capacitor.getPlatform() === 'android' ? registerPlugin('Shared') : null;

/** Hands over files that other Android apps shared to SnapFind, now and whenever more arrive. Returns a way to stop. */
export function onShared(use, say) {
  if (!Shared) return () => {};
  const collect = async () => {
    const { files, failed } = await Shared.take();
    const ready = await Promise.all(files.map(async ({ path, name, type }) => {
      const blob = await (await fetch(window.Capacitor.convertFileSrc(path))).blob();
      return new File([blob], name, { type });
    }));
    if (ready.length) use(ready);
    if (failed) say("That app didn't let SnapFind open what you shared. Save it to your phone, then use Add.");
  };
  collect();
  const listening = Shared.addListener('arrived', collect);
  return () => { listening.then((l) => l.remove()); };
}
