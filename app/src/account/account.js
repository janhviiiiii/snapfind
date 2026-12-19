import { call } from '../api.js';

/** Everything the account screens ask the server for. */
export const signIn = (form) => call('/account/sign-in', { method: 'POST', body: form });
export const signUp = (form) => call('/account/sign-up', { method: 'POST', body: form });
export const recover = (form) => call('/account/recover', { method: 'POST', body: form });
export const changePassword = (current, next) => call('/account/password', { method: 'POST', body: { current, next } });
export const newRecoveryCode = (password) => call('/account/recovery-code', { method: 'POST', body: { password } });

/** Leaving starts the page afresh, so nothing of yours stays in this tab's memory. */
const leaveAfter = async (request) => {
  await request;
  location.replace('/');
};
export const signOut = () => leaveAfter(call('/account/sign-out', { method: 'POST' }));
export const signOutEverywhere = () => leaveAfter(call('/account/sign-out-everywhere', { method: 'POST' }));
export const deleteAccount = (password) => leaveAfter(call('/account/delete', { method: 'POST', body: { password } }));

/** The page starts afresh here too, in every open tab, so the demo and your own things never mix on screen. */
const tabs = new BroadcastChannel('snapfind');
tabs.onmessage = () => location.replace('/');
export const lookAtDemo = async (on) => {
  await call('/demo', { method: 'POST', body: { on } });
  tabs.postMessage('switched');
  location.replace('/');
};
