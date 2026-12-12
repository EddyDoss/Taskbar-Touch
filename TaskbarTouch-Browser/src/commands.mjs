import { centerWindowInMonitor, validateCommand } from './protocol.mjs';

/**
 * Les commandes concernent toujours LA fenêtre parente de l'onglet.
 * Une sélection / un changement d'écran ne détache JAMAIS l'onglet.
 */
export async function executeCommand(message, chromeApi) {
  let cmd = validateCommand(message);
  // Une commande en attente est vérifiée à son exécution, pas uniquement à sa réception.
  if (cmd.type === 'minimizeWindow') {
    await chromeApi.windows.get(cmd.windowId);
    await chromeApi.windows.update(cmd.windowId, { state: 'minimized' });
    return 'Fenêtre réduite';
  }
  let tab;
  try { tab = await chromeApi.tabs.get(cmd.tabId); }
  catch (error) { throw Object.assign(new Error('Onglet indisponible : actualisez la liste'), {code:'TAB_UNAVAILABLE'}); }
  if (tab.windowId !== cmd.windowId) throw Object.assign(new Error('Onglet déplacé depuis la dernière synchronisation'), {code:'TAB_UNAVAILABLE'});
  if (cmd.type === 'layoutTab') {
    const m = cmd.monitor;
    if (cmd.layout === 'maximize') cmd = { ...cmd, type: 'toggleMaximizeWindow' };
    else {
      const w = await chromeApi.windows.get(tab.windowId);
      if (w.state !== 'normal') await chromeApi.windows.update(tab.windowId, { state: 'normal' });
      const horizontal = cmd.layout === 'left' || cmd.layout === 'right';
      const width = horizontal ? Math.floor(m.width / 2) : m.width;
      const height = horizontal ? m.height : Math.floor(m.height / 2);
      const pos = { left: m.x + (cmd.layout === 'right' ? width : 0),
        top: m.y + (cmd.layout === 'bottom' ? height : 0),
        width: cmd.layout === 'right' ? m.width - width : width,
        height: cmd.layout === 'bottom' ? m.height - height : height };
      const actual = await chromeApi.windows.update(tab.windowId, pos);
      await chromeApi.tabs.update(cmd.tabId, { active: true });
      await chromeApi.windows.update(tab.windowId, { focused: true });
      if ((Number.isFinite(actual?.width) && Math.abs(actual.width - pos.width) > 24) ||
          (Number.isFinite(actual?.height) && Math.abs(actual.height - pos.height) > 24))
        throw new Error('La fenêtre impose une taille minimale différente');
      return 'Fenêtre parente disposée, onglets conservés';
    }
  }
  if (cmd.type === 'touchTab') {
    const win = await chromeApi.windows.get(tab.windowId);
    const m = cmd.monitor;
    const cx = Number(win.left) + Number(win.width) / 2;
    const cy = Number(win.top) + Number(win.height) / 2;
    const onTarget = m == null || (Number.isFinite(cx) && Number.isFinite(cy) &&
      cx >= m.x && cx < m.x + m.width && cy >= m.y && cy < m.y + m.height);
    if (cmd.allowMinimize && (!cmd.maximize || (cmd.directMaximize && win.state === 'maximized')) &&
        tab.active && win.focused && win.state !== 'minimized' && onTarget) {
      await chromeApi.windows.update(tab.windowId, { state: 'minimized' });
      return 'Fenêtre parente réduite';
    }
    if (cmd.toggleMaximize && onTarget) cmd = { ...cmd, type: 'toggleMaximizeWindow' };
    else if (m == null) {
      if (win.state === 'minimized') await chromeApi.windows.update(tab.windowId, { state: 'normal' });
      await chromeApi.tabs.update(cmd.tabId, { active: true });
      if (cmd.maximize) await chromeApi.windows.update(tab.windowId, { state: 'maximized' });
      await chromeApi.windows.update(tab.windowId, { focused: true });
      return 'Onglet activé sans déplacement';
    } else cmd = { ...cmd, type: 'moveTab' };
  }
  if (cmd.type === 'toggleMaximizeWindow') {
    const win = await chromeApi.windows.get(cmd.windowId);
    const next = win.state === 'maximized' ? 'normal' : 'maximized';
    await chromeApi.tabs.update(cmd.tabId, { active: true });
    await chromeApi.windows.update(cmd.windowId, { state: next });
    await chromeApi.windows.update(cmd.windowId, { focused: true });
    return next === 'maximized' ? 'Fenêtre agrandie' : 'Fenêtre restaurée';
  }
  if (cmd.type === 'closeTab') {
    // On ferme uniquement cet onglet, dans sa fenêtre parente d'origine.
    // La confirmation de sauvegarde ou d'avant-fermeture reste gérée par Chrome.
    await chromeApi.tabs.remove(cmd.tabId);
    return 'Onglet fermé dans sa fenêtre d’origine';
  }
  if (cmd.type === 'activateTab') {
    const w = await chromeApi.windows.get(tab.windowId);
    if (w.state === 'minimized') await chromeApi.windows.update(tab.windowId, { state: 'normal' });
    await chromeApi.tabs.update(cmd.tabId, { active: true });
    await chromeApi.windows.update(tab.windowId, { focused: true });
    return 'Onglet activé dans sa fenêtre d’origine';
  }
  if (cmd.type === 'moveTab') {
    const current = await chromeApi.windows.get(tab.windowId);
    const m = cmd.monitor;
    const cx = Number(current.left) + Number(current.width) / 2;
    const cy = Number(current.top) + Number(current.height) / 2;
    const onDestination = Number.isFinite(cx) && Number.isFinite(cy) &&
      cx >= m.x && cx < m.x + m.width && cy >= m.y && cy < m.y + m.height;
    const wasMaximized = current.state === 'maximized';
    if (current.state === 'minimized' || (wasMaximized && !onDestination))
      await chromeApi.windows.update(tab.windowId, { state: 'normal' });
    if (!onDestination) {
      // Déplace le navigateur complet : tous ses onglets restent dans le même parent.
      // chrome.windows.create({tabId}) serait un détachement et est interdit ici.
      const pos = centerWindowInMonitor(m);
      await chromeApi.windows.update(tab.windowId, pos);
    }
    await chromeApi.tabs.update(cmd.tabId, { active: true });
    // Si la fenêtre était déjà maximisée, préserver cet état même après un déplacement simple.
    if (cmd.maximize || (wasMaximized && !onDestination))
      await chromeApi.windows.update(tab.windowId, { state: 'maximized' });
    await chromeApi.windows.update(tab.windowId, { focused: true });
    return cmd.maximize ? 'Fenêtre parente déplacée et agrandie' :
      onDestination ? 'Onglet activé dans sa fenêtre' : 'Fenêtre parente déplacée, onglets conservés';
  }
  throw new Error('Commande inconnue');
}
