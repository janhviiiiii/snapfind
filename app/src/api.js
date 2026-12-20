export const isPhoneApp = Boolean(window.Capacitor?.isNativePlatform?.());

/** On a website, rather than your own computer or the phone app. Free web hosts sleep, and take a while to wake. */
export const hosted = !isPhoneApp && location.protocol === 'https:';

/** Where the Java server is. Empty means "the same place this page came from". */
export const server = {
  // A website always uses its own server. An address saved by an older version would be blocked, and shut people out.
  get url() { return (hosted ? null : localStorage.getItem('server')) ?? import.meta.env.VITE_API_URL ?? ''; },
  set url(v) { localStorage.setItem('server', v); },
  get token() { return localStorage.getItem('token') ?? ''; },
  set token(v) { v ? localStorage.setItem('token', v) : localStorage.removeItem('token'); },
};

export class ApiError extends Error {
  constructor(message, status) {
    super(message);
    this.status = status;
  }
}

async function send(path, { method = 'GET', body, signal, timeout } = {}) {
  const headers = { 'X-SnapFind': '1' };
  if (server.token) headers.Authorization = `Bearer ${server.token}`;
  if (body && !(body instanceof FormData || body instanceof Blob)) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(body);
  }
  try {
    return await fetch(`${server.url}/api${path}`, { method, headers, body, signal: timeout ? AbortSignal.timeout(timeout) : signal });
  } catch (e) {
    if (e.name === 'AbortError') throw e;
    throw new ApiError(isPhoneApp ? "Can't reach that computer. Check the address, that both are on the same Wi-Fi, and that your phone lets SnapFind connect to nearby devices." : hosted ? "Can't reach the server. Check your internet connection." : "Can't reach SnapFind. Is it running?", 0);
  }
}

export async function call(path, options) {
  const res = await send(path, options);
  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    throw new ApiError(hosted ? "The server isn't answering. Try again in a minute." : "That address isn't a SnapFind server", 502);
  }
  if (res.status === 401 && !/^\/(login|account\/(sign-in|recover))$/.test(path)) dispatchEvent(new Event('snapfind:locked'));
  if (!res.ok) throw new ApiError(data?.message || 'Something went wrong. Try again.', res.status);
  return data;
}

/** For answers that are a file, not data. */
export async function callForFile(path, body) {
  const res = await send(path, { method: 'POST', body });
  if (res.ok) return res.blob();
  throw new ApiError((await res.json().catch(() => null))?.message || "That file couldn't be made", res.status);
}

/** In the phone app a switched-off computer never answers, so give up after a while. A hosted demo may just be waking up. */
export const getStatus = () => call('/status', { timeout: isPhoneApp ? 10000 : undefined });

const withToken = (url) => (server.token ? `${url}${url.includes('?') ? '&' : '?'}token=${server.token}` : url);
export const backupUrl = () => withToken(`${server.url}/api/backup`);
export const phoneCodeUrl = (url) => `${server.url}/api/phone/qr?url=${encodeURIComponent(url)}`;
export const thumbUrl = (id) => withToken(`${server.url}/api/thumbs/${id}`);
export const fileUrl = (id, download) => withToken(`${server.url}/api/files/${id}${download ? '?download=true' : ''}`);
