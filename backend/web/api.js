// Dünner Client für die Koe-API (gleicher Ursprung wie die Seite, Bearer-Token aus localStorage).

const TOKEN_KEY = "koe.token";

export class AuthError extends Error {}
export class NetworkError extends Error {}

export const getToken = () => localStorage.getItem(TOKEN_KEY);
export const setToken = (t) => localStorage.setItem(TOKEN_KEY, t);
export const clearToken = () => localStorage.removeItem(TOKEN_KEY);

async function request(path, { method = "GET", token = getToken() } = {}) {
  let res;
  try {
    res = await fetch(path, { method, headers: { Authorization: `Bearer ${token}` } });
  } catch {
    throw new NetworkError("Backend nicht erreichbar");
  }
  if (res.status === 401) throw new AuthError("Profil-Code ungültig");
  if (!res.ok) throw new Error(`Fehler ${res.status}`);
  return res.status === 204 ? null : res.json();
}

export const get = (path) => request(path);
export const post = (path) => request(path, { method: "POST" });

/** Prüft einen Profil-Code, ohne ihn zu speichern. */
export const checkToken = (token) => request("/profiles/me", { token });

/** /health braucht keinen Token. */
export async function health() {
  try {
    const res = await fetch("/health");
    return res.ok ? await res.json() : null;
  } catch {
    return null;
  }
}
