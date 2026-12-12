/**
 * Favicon PNG 24x24. Utilise l'API interne favicon; ni les URL des sites,
 * ni leur contenu ne sont transmis à Windows. Absence d'icône => null.
 */
const cache = new Map();
const pending = new Set();
const MAX_CACHE = 320;
// Notifier dès les premières icônes prêtes, sans saturer le pont Native Messaging.
let lastEarlyNotifyAt = 0;
const ICON_PIXELS = 24;
const MAX_PNG_BYTES = 13_500; // base64 < 18 kB, agent limite à 35k caractères

function keyFor(tab) {
  return `${tab.url || ''}::${tab.favIconUrl || ''}`;
}
function toBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  let binary = '';
  for (let i = 0; i < bytes.length; i += 4096) {
    binary += String.fromCharCode(...bytes.subarray(i, i + 4096));
  }
  return btoa(binary);
}
async function convertPng(blob) {
  if (!blob || blob.size > 90_000) return null;
  try {
    const bitmap = await createImageBitmap(blob);
    const canvas = new OffscreenCanvas(ICON_PIXELS, ICON_PIXELS);
    const context = canvas.getContext('2d');
    if (!context) { bitmap.close?.(); return null; }
    context.clearRect(0, 0, ICON_PIXELS, ICON_PIXELS);
    context.drawImage(bitmap, 0, 0, ICON_PIXELS, ICON_PIXELS);
    bitmap.close?.();
    const output = await canvas.convertToBlob({ type: 'image/png' });
    if (output.size > MAX_PNG_BYTES) return null;
    return toBase64(await output.arrayBuffer());
  } catch { return null; }
}
async function readFavicon(tab) {
  // Chrome favicon API fonctionne sans autorisation réseau sur les sites.
  if (!tab.url || !/^(https?|file):/i.test(tab.url)) return null;
  const url = new URL(chrome.runtime.getURL('/_favicon/'));
  url.searchParams.set('pageUrl', tab.url);
  url.searchParams.set('size', String(ICON_PIXELS));
  try {
    const response = await fetch(url, { signal: AbortSignal.timeout(2500) });
    if (!response.ok) return null;
    return await convertPng(await response.blob());
  } catch { return null; }
}

export function peekIcon(tab) {
  const hit = cache.get(keyFor(tab));
  return hit && hit.until > Date.now() ? hit.icon : null;
}

/** Charge opportuniste avec délai; ne bloque jamais l'envoi des titres d'onglets. */
export async function warmIcons(tabs, notify) {
  const items = (tabs || []).filter(t => Number.isInteger(t?.id) && t.url && !t.incognito);
  let changed = false;
  let cursor = 0;
  async function worker() {
    while (cursor < items.length) {
      const tab = items[cursor++];
      const key = keyFor(tab);
      if ((cache.get(key)?.until || 0) > Date.now() || pending.has(key)) continue;
      pending.add(key);
      try {
        const icon = await readFavicon(tab);
        cache.set(key, { icon, until: Date.now() + (icon ? 300_000 : 3_000) });
        if (icon) {
          changed = true;
          const now = Date.now();
          if (now - lastEarlyNotifyAt >= 400) {
            lastEarlyNotifyAt = now;
            notify(); // Premier favicon visible avant la fin de tous les chargements.
          }
        }
        if (cache.size > MAX_CACHE) cache.delete(cache.keys().next().value);
      } finally { pending.delete(key); }
    }
  }
  await Promise.all([worker(), worker(), worker()]);
  if (changed) notify();
}
