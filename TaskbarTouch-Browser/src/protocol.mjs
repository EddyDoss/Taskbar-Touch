/* Taskbar Touch Browser Bridge v1 — fonctions pures testables sans navigateur. */
export const HOST_NAME = 'com.taskbartouch.bridge';
export const PROTOCOL_VERSION = 1;
export const MAX_WINDOWS = 100;
export const MAX_TABS = 700;
export const MAX_SNAPSHOT_BYTES = 800_000; // Windows NativeFrames: 1 000 000 bytes maximum.
export const ICON_BUDGET_BYTES = 210_000;
const encoder = new TextEncoder();

export function detectBrowser(userAgent = '') {
  return /(?:Edg|Edge|EdgA|EdgiOS)\//i.test(userAgent) ? 'edge' : 'chrome';
}

export function clipTitle(value, max = 220) {
  const text = typeof value === 'string' ? value.trim() : '';
  return text.slice(0, max) || 'Sans titre';
}

export function isPositiveId(value) {
  return Number.isSafeInteger(value) && value > 0;
}

export function safeMonitor(monitor) {
  if (!monitor || typeof monitor !== 'object') throw new Error('Moniteur manquant');
  const { x, y, width, height } = monitor;
  if (![x, y, width, height].every(Number.isFinite)) throw new Error('Coordonnées écran invalides');
  if (!Number.isInteger(x) || !Number.isInteger(y) || !Number.isInteger(width) || !Number.isInteger(height))
    throw new Error('Coordonnées écran non entières');
  if (Math.abs(x) > 100000 || Math.abs(y) > 100000 || width < 250 || height < 250 || width > 20000 || height > 20000)
    throw new Error('Dimensions de moniteur incohérentes');
  return { x, y, width, height };
}

/** Le moniteur transmis est sa zone de travail (sans barre des tâches Windows). */
export function centerWindowInMonitor(monitor) {
  const m = safeMonitor(monitor);
  // Réserver un peu d'espace autour du navigateur, y compris en mode portrait.
  const width = Math.max(250, Math.min(m.width, Math.round(m.width * 0.88), 1220));
  const height = Math.max(250, Math.min(m.height, Math.round(m.height * 0.88), 920));
  return {
    left: m.x + Math.floor((m.width - width) / 2),
    top: m.y + Math.floor((m.height - height) / 2),
    width, height
  };
}

function toInt(n, fallback = 0) { return Number.isInteger(n) ? n : fallback; }

// Le type popup n'est PAS une preuve de PWA. Seul l'agent lit l'identité Windows.
export function browserWindowKind(win) {
  return win?.type === 'popup' ? 'popup' : 'normal';
}
function tabToWire(t, icon) {
  return { id: t.id, title: clipTitle(t.title), active: !!t.active, faviconPngBase64: icon || null };
}

/** Aucun URL, historique ou contenu de page n'est transmis à l'agent. */
export function makeSnapshot(browser, windows, iconByTabId = new Map()) {
  const result = { type: 'snapshot', browser: browser === 'edge' ? 'edge' : 'chrome', windows: [] };
  let count = 0;
  let iconsBytes = 0;
  for (const w of (windows || []).slice(0, MAX_WINDOWS)) {
    if (!isPositiveId(w?.id) || !['normal', 'popup'].includes(w.type) || w.incognito) continue;
    const tabs = [];
    for (const t of (w.tabs || [])) {
      if (count >= MAX_TABS) break;
      if (!isPositiveId(t?.id) || t.incognito) continue;
      let icon = iconByTabId.get(t.id);
      if (typeof icon !== 'string' || icon.length > 24_000 || iconsBytes + icon.length > ICON_BUDGET_BYTES) icon = null;
      if (icon) iconsBytes += icon.length;
      tabs.push(tabToWire(t, icon));
      count++;
    }
    const kind = browserWindowKind(w);
    result.windows.push({
      id: w.id, left: toInt(w.left), top: toInt(w.top),
      width: Math.max(1, toInt(w.width, 1)), height: Math.max(1, toInt(w.height, 1)),
      focused: !!w.focused && w.state !== 'minimized', kind,
      state: ['normal', 'minimized', 'maximized', 'fullscreen'].includes(w.state) ? w.state : 'normal',
      tabs
    });
    if (count >= MAX_TABS) break;
  }
  // Bornage absolu de la trame. Retirer d'abord les icônes, puis les derniers onglets.
  // Windows refuserait une trame >= 1 000 000 octets.
  let serialized = JSON.stringify(result);
  if (encoder.encode(serialized).length > MAX_SNAPSHOT_BYTES) {
    for (const w of result.windows) for (const t of w.tabs) t.faviconPngBase64 = null;
    serialized = JSON.stringify(result);
    while (encoder.encode(serialized).length > MAX_SNAPSHOT_BYTES) {
      const last = [...result.windows].reverse().find(w => w.tabs.length);
      if (!last) break;
      last.tabs.pop();
      serialized = JSON.stringify(result);
    }
  }
  return result;
}

export function validateCommand(msg) {
  if (!msg || typeof msg !== 'object') throw new Error('Commande incorrecte');
  const { type, requestId } = msg;
  if (!['activateTab', 'moveTab', 'minimizeWindow', 'closeTab', 'toggleMaximizeWindow', 'touchTab', 'layoutTab'].includes(type)) throw new Error('Commande inconnue');
  if (typeof requestId !== 'string' || requestId.length < 4 || requestId.length > 100)
    throw new Error('Identifiant de requête invalide');
  if (!isPositiveId(msg.windowId)) throw new Error('Fenêtre invalide');
  if (type !== 'minimizeWindow' && !isPositiveId(msg.tabId)) throw new Error('Onglet invalide');
  if (type === 'moveTab' || type === 'layoutTab' || (type === 'touchTab' && msg.monitor != null)) safeMonitor(msg.monitor);
  if (type === 'layoutTab' && !['left','right','top','bottom','maximize'].includes(msg.layout)) throw new Error('Disposition inconnue');
  if (msg.maximize !== undefined && typeof msg.maximize !== 'boolean') throw new Error('Agrandissement invalide');
  if (msg.allowMinimize !== undefined && typeof msg.allowMinimize !== 'boolean') throw new Error('Réduction invalide');
  for (const flag of ['directMaximize','toggleMaximize']) if (msg[flag] !== undefined && typeof msg[flag] !== 'boolean') throw new Error('Option tactile invalide');
  if (msg.deadlineUtcMs !== undefined && !Number.isSafeInteger(msg.deadlineUtcMs))
    throw new Error('Échéance invalide');
  if (msg.deadlineUtcMs !== undefined && Date.now() > msg.deadlineUtcMs)
    throw new Error('Commande expirée : retoucher la ligne');
  return msg;
}
