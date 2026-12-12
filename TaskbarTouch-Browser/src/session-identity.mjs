const KEY = 'taskbarTouchBrowserSession';
/** Namespace non sensible : distinct par profil, stable lors d'une reconnexion au host.
 * storage.session le réinitialise à la fermeture/recharge du navigateur/extension. */
export async function browserSessionId(storage, randomUUID = () => crypto.randomUUID()) {
  const existing = (await storage.get(KEY))[KEY];
  if (typeof existing === 'string' && /^[0-9a-f]{32}$/.test(existing)) return existing;
  const id = randomUUID().replaceAll('-', '').toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(id)) throw new Error('Identité de session indisponible');
  await storage.set({ [KEY]: id });
  return id;
}
