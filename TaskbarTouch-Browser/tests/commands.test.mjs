import test from 'node:test';
import assert from 'node:assert/strict';
import { executeCommand } from '../src/commands.mjs';

function fakeChrome() {
  const ops=[];
  const tabs={ 34:{id:34,windowId:13}, 35:{id:35,windowId:13} };
  const windows={ 13:{id:13,state:'minimized',left:50,top:30,width:700,height:500} };
  return { ops, windowsState: windows, tabsState: tabs, tabs:{
    async get(id) { ops.push(['tab.get',id]); if(!tabs[id]) throw Error('onglet absent'); return tabs[id]; },
    async update(id,action){ ops.push(['tab.update',id,action]); if(action.active) for(const t of Object.values(tabs)) t.active=false; Object.assign(tabs[id],action); return {...tabs[id]}; },
    async remove(id){ ops.push(['tab.remove',id]); if(!tabs[id]) throw Error('onglet absent'); delete tabs[id]; }
  },windows:{
    async get(id){ ops.push(['win.get',id]); if(!windows[id]) throw Error('fenêtre absente'); return {...windows[id]}; },
    async update(id,action){ ops.push(['win.update',id,action]); Object.assign(windows[id], action); return {...windows[id]}; },
    async create(action){ ops.push(['win.create',action]); throw Error('Un onglet ne doit jamais être détaché !'); }
  }};
}
test('activer un onglet restaure puis met au premier plan',async()=>{
  const chrome=fakeChrome();
  const res=await executeCommand({type:'activateTab',requestId:'request01',tabId:34,windowId:13},chrome);
  assert.match(res,/activé/);
  assert.deepEqual(chrome.ops.slice(-3),[
    ['win.update',13,{state:'normal'}],['tab.update',34,{active:true}],['win.update',13,{focused:true}]
  ]);
});
test('déplacer un onglet vers écran 3 avec maximisation déplace la fenêtre entière',async()=>{
  const chrome=fakeChrome();
  const res=await executeCommand({type:'moveTab',requestId:'request02',tabId:34,windowId:13,monitor:{x:1920,y:0,width:900,height:1600},maximize:true},chrome);
  assert.equal(chrome.ops.filter(x=>x[0]==='win.create').length,0);
  assert.equal(chrome.windowsState[13].left>=1920,true);
  assert.equal(chrome.tabsState?.[35]?.windowId??13,13);
  assert.equal(chrome.windowsState[13].state,'maximized');
  assert.match(res,/agrandie/);
});
test('un onglet déjà sur le bon écran ne déplace ni ne détache la fenêtre',async()=>{
  const chrome=fakeChrome();
  chrome.windowsState[13]={id:13,state:'normal',left:1940,top:20,width:520,height:550};
  const message={type:'moveTab',requestId:'request22',tabId:34,windowId:13,
    monitor:{x:1920,y:0,width:900,height:1600},maximize:false};
  const result=await executeCommand(message,chrome);
  assert.match(result,/activé/);
  assert.equal(chrome.ops.filter(x=>x[0]==='win.create').length,0);
  assert.equal(chrome.ops.filter(x=>x[0]==='win.update' && x[2].left!==undefined).length,0);
  assert.ok(chrome.ops.some(x=>x[0]==='tab.update' && x[1]===34));
});
test('double appui sur écran courant maximise sans déplacer',async()=>{
  const chrome=fakeChrome();
  chrome.windowsState[13]={id:13,state:'normal',left:1940,top:20,width:520,height:550};
  await executeCommand({type:'moveTab',requestId:'request23',tabId:34,windowId:13,
    monitor:{x:1920,y:0,width:900,height:1600},maximize:true},chrome);
  assert.equal(chrome.ops.filter(x=>x[0]==='win.create').length,0);
  assert.ok(chrome.ops.some(x=>x[0]==='win.update' && x[2].state==='maximized'));
});
test('fenêtre maximisée : déplacement simple conserve agrandissement',async()=>{
  const chrome=fakeChrome();
  chrome.windowsState[13].state = 'maximized';
  await executeCommand({type:'moveTab',requestId:'request24',tabId:34,windowId:13,
    monitor:{x:1920,y:0,width:900,height:1600},maximize:false},chrome);
  assert.equal(chrome.windowsState[13].state,'maximized');
  assert.ok(chrome.ops.some(x=>x[0]==='win.update' && x[2].left>=1920));
});
test('minimiser une fenêtre Chromium',async()=>{
  const chrome=fakeChrome();
  await executeCommand({type:'minimizeWindow',requestId:'request03',windowId:13},chrome);
  assert.deepEqual(chrome.ops.at(-1), ['win.update',13,{state:'minimized'}]);
});
test('rejeter un onglet dont le parent a changé',async()=>{
  const chrome=fakeChrome();
  await assert.rejects(executeCommand({type:'activateTab',requestId:'request04',tabId:34,windowId:999},chrome),/déplacé/);
});


test('R9.4 : sélectionner un onglet favori active son parent, sans détacher ses voisins', async () => {
  const chrome = fakeChrome();
  const parentId = chrome.tabsState[34].windowId;
  const siblingParentId = chrome.tabsState[35].windowId;
  const res = await executeCommand({type:'activateTab',requestId:'fav94_act',tabId:34,windowId:parentId},chrome);
  assert.match(res,/fenêtre d’origine/);
  assert.ok(chrome.ops.some(([op, id, opts]) => op === 'tab.update' && id === 34 && opts.active === true));
  assert.ok(chrome.ops.some(([op, id, opts]) => op === 'win.update' && id === parentId && opts.focused === true));
  assert.equal(chrome.tabsState[34].windowId, parentId);
  assert.equal(chrome.tabsState[35].windowId, siblingParentId);
  assert.equal(chrome.ops.filter(([op]) => op === 'win.create').length, 0);

  const monitor={x:1920,y:0,width:900,height:1600};
  await executeCommand({type:'moveTab',requestId:'fav94_move',tabId:34,windowId:parentId,monitor,maximize:true},chrome);
  assert.equal(chrome.tabsState[34].windowId, parentId);
  assert.equal(chrome.tabsState[35].windowId, siblingParentId);
  assert.equal(chrome.windowsState[parentId].state, 'maximized');
  assert.ok(chrome.windowsState[parentId].left >= monitor.x);
  assert.equal(chrome.ops.filter(([op]) => op === 'win.create').length, 0);
});

test('R9.7 : fermer un onglet ne ferme pas Chrome ni ses onglets voisins', async () => {
  const chrome = fakeChrome();
  await executeCommand({type:'closeTab',requestId:'close97',windowId:13,tabId:34}, chrome);
  assert.equal(chrome.tabsState[34], undefined);
  assert.equal(chrome.tabsState[35].windowId, 13);
  assert.equal(chrome.ops.filter(([op]) => op === 'win.create' || op === 'win.remove').length, 0);
  assert.deepEqual(chrome.ops.at(-1), ['tab.remove',34]);
});

test('R9.7 : appui long agrandir/restaurer ne détache aucun onglet', async () => {
  const chrome = fakeChrome();
  chrome.windowsState[13].state = 'maximized';
  const r = await executeCommand({type:'toggleMaximizeWindow',requestId:'toggle97',windowId:13,tabId:34}, chrome);
  assert.match(r,/restaurée/);
  assert.equal(chrome.windowsState[13].state, 'normal');
  assert.equal(chrome.tabsState[35].windowId,13);
  assert.equal(chrome.ops.filter(([op]) => op === 'win.create').length,0);
});

const touch = {type:'touchTab',requestId:'touch-r99',tabId:34,windowId:13,
  monitor:{x:0,y:0,width:1920,height:1080},maximize:false,allowMinimize:true};
test('R9.9 : onglet déjà actif et fenêtre réellement devant = réduire le parent',async()=>{
  const chrome=fakeChrome();
  Object.assign(chrome.windowsState[13],{state:'normal',focused:true});
  chrome.tabsState[34].active=true;
  await executeCommand(touch,chrome);
  assert.equal(chrome.windowsState[13].state,'minimized');
  assert.equal(chrome.tabsState[35].windowId,13);
});
test('R9.9 : onglet inactif, même si Chrome est devant = sélectionner, pas réduire',async()=>{
  const chrome=fakeChrome(); Object.assign(chrome.windowsState[13],{state:'normal',focused:true});
  chrome.tabsState[34].active=false; chrome.tabsState[35].active=true;
  await executeCommand(touch,chrome);
  assert.equal(chrome.windowsState[13].state,'normal');
  assert.equal(chrome.tabsState[34].active,true);
});
test('R9.9 : état changé à la souris = réactiver sans minimisation erronée',async()=>{
  const chrome=fakeChrome(); Object.assign(chrome.windowsState[13],{state:'normal',focused:false});
  chrome.tabsState[34].active=true;
  await executeCommand(touch,chrome);
  assert.equal(chrome.windowsState[13].state,'normal');
  assert.equal(chrome.windowsState[13].focused,true);
});
test('R9.9 : bouton écran et double appui interdisent la minimisation',async()=>{
  for(const opts of [{allowMinimize:false,maximize:false},{allowMinimize:true,maximize:true}]){
    const chrome=fakeChrome(); Object.assign(chrome.windowsState[13],{state:'normal',focused:true});
    chrome.tabsState[34].active=true;
    await executeCommand({...touch,...opts},chrome);
    assert.equal(chrome.windowsState[13].state, opts.maximize ? 'maximized':'normal');
  }
});
test('R9.9 : actif sur autre écran = déplacer tous les onglets vers le favori',async()=>{
  const chrome=fakeChrome(); Object.assign(chrome.windowsState[13],{state:'normal',focused:true});
  chrome.tabsState[34].active=true;
  await executeCommand({...touch,monitor:{x:1920,y:0,width:900,height:1600}},chrome);
  assert.ok(chrome.windowsState[13].left>=1920);
  assert.equal(chrome.windowsState[13].state,'normal');
  assert.equal(chrome.tabsState[35].windowId,13);
});
test('R9.9 : requête expirée sans aucun appel de manipulation navigateur',async()=>{
  const chrome=fakeChrome();
  await assert.rejects(executeCommand({...touch,deadlineUtcMs:Date.now()-5000},chrome),/expirée/);
  assert.equal(chrome.ops.length,0);
});
