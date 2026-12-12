const $ = id => document.getElementById(id);
let messages = null, language = null;
const text = key => messages?.[key]?.message || chrome.i18n.getMessage(key) || key;
async function languageFor(preference) {
  const wanted = ['fr','en'].includes(preference) ? preference : (chrome.i18n.getUILanguage().startsWith('fr') ? 'fr' : 'en');
  if (wanted === language) return;
  messages = await (await fetch(chrome.runtime.getURL(`_locales/${wanted}/messages.json`))).json();
  language = wanted; document.documentElement.lang = wanted;
  document.querySelectorAll('[data-i18n]').forEach(node => {node.textContent = text(node.dataset.i18n);});
}
async function send(type, extra = {}) { return chrome.runtime.sendMessage({ type, ...extra }); }
async function show(status) {
  await languageFor(status?.uiLanguage);
  if (!status || status.error) { $('details').textContent=status?.error || text('workererror');return; }
  $('extension-id').textContent=status.extensionId || chrome.runtime.id;
  $('dot').classList.toggle('online',status.connected);
  $('status').textContent=text(!status.enabled?'off':status.connected?'connected':'disconnected');
  $('tabs').textContent=status.tabs; $('windows').textContent=status.windows;
  $('enabled').checked=status.enabled; $('browser').value=status.browserOverride;
  const error=status.lastError || '';
  $('details').textContent=status.connected
    ? `${status.agent || 'Agent'} · ${status.browser} · Extension ${status.version || '—'} · ${text('lastsent')} ${status.lastSync ? new Date(status.lastSync).toLocaleTimeString(language) : '—'}`
    : status.agentPaused ? text('agentpaused')
    : /host not found/i.test(error) ? text('hostmissing')+' '+error
    : /forbidden|not allowed|access.*denied/i.test(error) ? text('forbidden')+' '+error
    : error || text('launch');
}
async function refresh() { try {await show(await send('getStatus'));} catch(e) {$('details').textContent=String(e);} }
$('reconnect').addEventListener('click',async()=>{await show(await send('reconnect'));setTimeout(refresh,900);});
$('enabled').addEventListener('change',async()=>show(await send('setSettings',{enabled:$('enabled').checked})));
$('browser').addEventListener('change',async()=>show(await send('setSettings',{browserOverride:$('browser').value})));
$('copy-id').addEventListener('click',async()=>{try {await navigator.clipboard.writeText(chrome.runtime.id);$('copy-id').textContent=text('copied');}catch {$('details').textContent=text('copyerror');}});
void refresh();setInterval(refresh,3000);
