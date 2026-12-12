import { capabilityInfo } from "./capabilities.mjs";
let uiLanguage = null;
import { HOST_NAME, PROTOCOL_VERSION, detectBrowser, makeSnapshot } from './protocol.mjs';
import { executeCommand } from './commands.mjs';
import { WindowCommandQueue } from './command-queue.mjs';
import { browserSessionId } from './session-identity.mjs';
const commandQueue = new WindowCommandQueue();
let sessionIdPromise = null;
let helloTimer = null;
function cancelHello() { if (helloTimer !== null) clearTimeout(helloTimer); helloTimer = null; }
function resetConnectionMetrics() { lastTabCount = 0; lastWindowCount = 0; lastSync = 0; }
import { peekIcon, warmIcons } from './favicon.mjs';

// Service worker MV3 : la connexion Native Messaging persistante est maintenue
// pendant que l'agent est actif. En cas de crash, re-essai avec backoff et alarm.
const RECONNECT_ALARM = 'taskbartouch.native.reconnect';
const STATUS_ALARM = 'taskbartouch.native.check';
const SNAPSHOT_DEBOUNCE_MS = 220;
const HOST_RETRY_MAX_MS = 60_000;

let nativePort = null;
let ready = false;
let connecting = false;
let enabled = true;
let overrideBrowser = 'auto';
let retryCount = 0;
let retryTimer = null;
let snapshotTimer = null;
let snapshotInFlight = false;
let snapshotQueued = false;
let lastError = '';
let lastSync = 0;
let lastAgent = '';
let lastTabCount = 0;
let lastWindowCount = 0;
let initialized = false;
let agentPaused = false;

function browserName() {
  return overrideBrowser === 'edge' || overrideBrowser === 'chrome'
    ? overrideBrowser : detectBrowser(globalThis.navigator?.userAgent || '');
}

function updateBadge() {
  const text = !enabled ? '' : ready ? 'ON' : '!';
  chrome.action.setBadgeText({ text }).catch(() => {});
  chrome.action.setBadgeBackgroundColor({ color: ready ? '#17875C' : '#9E5666' }).catch(() => {});
}
function errorText(error) { return String(error?.message || error || 'Erreur inconnue').slice(0, 180); }

function cancelRetry() {
  if (retryTimer !== null) clearTimeout(retryTimer);
  retryTimer = null;
  chrome.alarms.clear(RECONNECT_ALARM).catch(() => {});
}
function scheduleRetry() {
  if (!enabled || agentPaused || nativePort || connecting) return;
  retryCount++;
  const wait = Math.min(HOST_RETRY_MAX_MS, 1500 * 2 ** Math.min(retryCount - 1, 6));
  cancelRetry();
  // setTimeout accélère le retour tant que le worker est actif.
  retryTimer = setTimeout(() => {
    retryTimer = null;
    void openNative();
  }, wait);
  // L'alarme survit à la mise en sommeil éventuelle du worker MV3.
  chrome.alarms.create(RECONNECT_ALARM, { when: Date.now() + Math.max(30_000, wait) }).catch(() => {});
}
function post(message, expectedPort = nativePort) {
  if (!nativePort || nativePort !== expectedPort || !enabled) return false;
  try {
    nativePort.postMessage(message);
    return true;
  } catch (e) {
    lastError = errorText(e);
    return false;
  }
}
async function openNative() {
  if (!enabled || agentPaused || nativePort || connecting) return;
  connecting = true;
  cancelRetry();
  try {
    const sessionId = await (sessionIdPromise ||= browserSessionId(chrome.storage.session));
    if (!enabled || agentPaused) return;
    const candidate = chrome.runtime.connectNative(HOST_NAME);
    nativePort = candidate;
    ready = false;
    updateBadge();
    candidate.onMessage.addListener(message => {
      if (nativePort !== candidate || !message || typeof message !== 'object') return;
      if (message.type === 'agentStopped' && message.protocol === PROTOCOL_VERSION) {
        pauseForAgent(candidate);
      } else if (message.type === 'capabilitiesRequest' && typeof message.probeId === 'string' && /^[0-9a-f]{32}$/i.test(message.probeId)) {
        post({ type:'capabilities', probeId:message.probeId, ...capabilityInfo(chrome.runtime) }, candidate);
      } else if (message.type === 'uiLanguage') {
        if (['fr','en'].includes(message.language)) uiLanguage = message.language;
      } else if (message.type === 'hello') {
        if (['fr','en'].includes(message.language)) uiLanguage = message.language;
        cancelHello();
        if (message.protocol !== PROTOCOL_VERSION) {
          lastError = 'Version de protocole agent incompatible';
          candidate.disconnect();
          return;
        }
        lastAgent = typeof message.agent === 'string' ? message.agent : 'Taskbar Touch';
        ready = true;
        retryCount = 0;
        lastError = '';
        updateBadge();
        scheduleSnapshot(0);
      } else if (['activateTab', 'moveTab', 'minimizeWindow', 'closeTab', 'toggleMaximizeWindow', 'touchTab', 'layoutTab'].includes(message.type)) {
        if (ready) void handleCommand(message, candidate);
      }
    });
    candidate.onDisconnect.addListener(() => {
      if (nativePort !== candidate) return;
      const runtimeError = chrome.runtime.lastError?.message;
      lastError = runtimeError || lastError || 'Agent déconnecté';
      cancelHello();
      nativePort = null;
      ready = false;
      resetConnectionMetrics();
      updateBadge();
      scheduleRetry();
    });
    helloTimer = setTimeout(() => {
      if (nativePort === candidate && !ready) {
        lastError = 'Agent lancé mais sans réponse : vérifier sa version et ses journaux';
        candidate.disconnect();
      }
    }, 9000);
    post({ type: 'hello', browser: browserName(), sessionId, ...capabilityInfo(chrome.runtime) }, candidate);
  } catch (e) {
    nativePort = null;
    ready = false;
    lastError = errorText(e);
    sessionIdPromise = null;
    cancelHello();
    resetConnectionMetrics();
    updateBadge();
  } finally {
    connecting = false;
    if (!nativePort && enabled && !agentPaused) scheduleRetry();
  }
}

function pauseForAgent(port) {
  if (nativePort !== port) return;
  agentPaused = true;
  ready = false;
  cancelHello();
  cancelRetry();
  if (snapshotTimer !== null) clearTimeout(snapshotTimer);
  snapshotTimer = null;
  nativePort = null;
  resetConnectionMetrics();
  lastError = 'Agent Windows arrêté. Relancez l’agent, puis cliquez sur Reconnecter au PC.';
  void chrome.storage.session.set({ taskbarAgentPaused: true }).catch(() => {});
  port.disconnect();
  updateBadge();
}

async function handleCommand(message, originPort) {
  try {
    const text = await commandQueue.run(message.windowId, async () => {
      if (nativePort !== originPort || !ready) throw new Error('Connexion remplacée : commande annulée');
      return executeCommand(message, chrome);
    });
    post({ type: 'result', requestId: message.requestId, success: true, message: text }, originPort);
  } catch (e) {
    post({ type: 'result', requestId: String(message.requestId || ''), success: false, message: errorText(e), code: e?.code || 'BROWSER_ACTION_FAILED' }, originPort);
  } finally {
    scheduleSnapshot(120);
  }
}
function scheduleSnapshot(delay = SNAPSHOT_DEBOUNCE_MS) {
  if (!ready || !nativePort || !enabled) return;
  if (snapshotTimer !== null) clearTimeout(snapshotTimer);
  snapshotTimer = setTimeout(() => {
    snapshotTimer = null;
    void sendSnapshot();
  }, delay);
}
async function sendSnapshot() {
  if (!ready || !nativePort || !enabled) return;
  if (snapshotInFlight) { snapshotQueued = true; return; }
  snapshotInFlight = true;
  const originPort = nativePort;
  try {
    const browserWindows = await chrome.windows.getAll({ populate: true, windowTypes: ['normal', 'popup'] });
    const icons = new Map();
    const allTabs = [];
    for (const w of browserWindows) for (const tab of (w.tabs || [])) {
      allTabs.push(tab);
      const icon = peekIcon(tab);
      if (icon) icons.set(tab.id, icon);
    }
    const snapshot = makeSnapshot(browserName(), browserWindows, icons);
    if (post(snapshot, originPort)) {
      lastSync = Date.now();
      lastWindowCount = snapshot.windows.length;
      lastTabCount = snapshot.windows.reduce((sum, w) => sum + w.tabs.length, 0);
    }
    // Aucun blocage pour les favicons. Un second snapshot sera programmé si nouvelles icônes.
    void warmIcons(allTabs, () => scheduleSnapshot(180)).catch(() => {});
  } catch (e) {
    lastError = `Liste des onglets : ${errorText(e)}`;
  } finally {
    snapshotInFlight = false;
    if (snapshotQueued) { snapshotQueued = false; scheduleSnapshot(100); }
  }
}
async function configure() {
  if (initialized) return;
  initialized = true;
  try {
    const settings = await chrome.storage.local.get({ enabled: true, browserOverride: 'auto' });
    enabled = settings.enabled !== false;
    const pauseState = await chrome.storage.session.get({ taskbarAgentPaused: false });
    agentPaused = pauseState.taskbarAgentPaused === true;
    if (agentPaused) lastError = 'Agent Windows arrêté. Relancez l’agent, puis cliquez sur Reconnecter au PC.';
    overrideBrowser = ['auto', 'chrome', 'edge'].includes(settings.browserOverride) ? settings.browserOverride : 'auto';
  } catch (e) { lastError = errorText(e); }
  updateBadge();
  if (enabled) await openNative();
  chrome.alarms.create(STATUS_ALARM, { periodInMinutes: 1 }).catch(() => {});
}
function forceReconnect() {
  agentPaused = false;
  void chrome.storage.session.set({ taskbarAgentPaused: false }).catch(() => {});
  cancelHello();
  resetConnectionMetrics();
  retryCount = 0;
  cancelRetry();
  const old = nativePort;
  nativePort = null;
  ready = false;
  old?.disconnect();
  updateBadge();
  void openNative();
}
function currentState() {
  return {
    connected: ready, enabled, agentPaused, uiLanguage, ...capabilityInfo(chrome.runtime),
    browser: browserName(), browserOverride: overrideBrowser,
    host: HOST_NAME, protocol: PROTOCOL_VERSION,
    agent: lastAgent, lastError, lastSync,
    tabs: lastTabCount, windows: lastWindowCount
  };
}

// Enregistrer tous les listeners au niveau du module pour le cycle de vie MV3.
chrome.runtime.onInstalled.addListener(() => { void configure(); });
chrome.runtime.onStartup.addListener(() => { void configure(); });
chrome.alarms.onAlarm.addListener(alarm => {
  if (alarm.name === RECONNECT_ALARM && !nativePort) void openNative();
  if (alarm.name === STATUS_ALARM && enabled && !nativePort) void openNative();
});
chrome.runtime.onMessage.addListener((message, sender, sendResponse) => {
  if (sender.id !== chrome.runtime.id || !message || typeof message !== 'object') return false;
  if (message.type === 'getStatus') {
    sendResponse(currentState());
    return false;
  }
  if (message.type === 'reconnect') {
    forceReconnect();
    sendResponse(currentState());
    return false;
  }
  if (message.type === 'setSettings') {
    (async () => {
      if (typeof message.enabled === 'boolean') enabled = message.enabled;
      if (['auto', 'chrome', 'edge'].includes(message.browserOverride)) overrideBrowser = message.browserOverride;
      await chrome.storage.local.set({ enabled, browserOverride: overrideBrowser });
      if (!enabled) {
        cancelHello();
        resetConnectionMetrics();
        cancelRetry();
        const old = nativePort;
        nativePort = null; ready = false;
        old?.disconnect();
        updateBadge();
      } else forceReconnect();
      sendResponse(currentState());
    })().catch(e => sendResponse({ error: errorText(e) }));
    return true;
  }
  return false;
});
for (const event of [
  chrome.tabs.onCreated, chrome.tabs.onRemoved, chrome.tabs.onActivated,
  chrome.tabs.onUpdated, chrome.tabs.onMoved, chrome.tabs.onAttached,
  chrome.tabs.onDetached, chrome.tabs.onReplaced,
  chrome.windows.onCreated, chrome.windows.onRemoved,
  chrome.windows.onFocusChanged, chrome.windows.onBoundsChanged
]) {
  event?.addListener(() => scheduleSnapshot());
}

// Un worker MV3 peut redémarrer entre deux événements.
void configure();
