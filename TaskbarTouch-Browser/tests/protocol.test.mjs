import test from 'node:test';
import assert from 'node:assert/strict';
import { HOST_NAME, PROTOCOL_VERSION, detectBrowser, centerWindowInMonitor, makeSnapshot, validateCommand, browserWindowKind } from '../src/protocol.mjs';

test('contrat agent Windows inchangé', () => {
  assert.equal(HOST_NAME, 'com.taskbartouch.bridge');
  assert.equal(PROTOCOL_VERSION, 1);
  assert.equal(detectBrowser('Mozilla/5.0 Chrome/123.0 Edg/123.0'), 'edge');
  assert.equal(detectBrowser('Mozilla/5.0 Chrome/123.0'), 'chrome');
});
test('snapshot uniquement titres et favicons, pas les URL', () => {
  const windows = [{id: 10,type:'normal',left:-1920,top:0,width:1000,height:1900,focused:true,tabs:[
    {id:20,title:'UPS — page privée',url:'https://example.test/private?id=SECRET',active:true},
    {id:21,title:'Doc Excel',url:'https://example.test/info',active:false}
  ]}];
  const snap = makeSnapshot('edge',windows,new Map([[20,'abc']]));
  assert.deepEqual(snap.windows[0].tabs.map(t=>t.id),[20,21]);
  assert.equal(snap.windows[0].left,-1920);
  assert.equal(snap.browser,'edge');
  assert.equal(snap.windows[0].tabs[0].faviconPngBase64,'abc');
  assert.ok(!JSON.stringify(snap).includes('SECRET'));
});
test('limites privacy incognito et taille payload', () => {
  const windows = [
    {id:10,type:'normal',incognito:true,tabs:[{id:1}]},
    {id:11,type:'normal',tabs:Array.from({length:1200},(_,i)=>({id:i+1,title:'A'.repeat(400)}))}
  ];
  const snapshot = makeSnapshot('chrome',windows);
  assert.equal(snapshot.windows.length,1);
  assert.ok(snapshot.windows[0].tabs.length <= 700);
  assert.ok(new TextEncoder().encode(JSON.stringify(snapshot)).length < 800_100);
});
test('destination écran portrait, négative, conversion en centrage', () => {
  const bounds=centerWindowInMonitor({x:-1200,y:-1920,width:1200,height:1800});
  assert.ok(bounds.left < 0);
  assert.ok(bounds.top < 0);
  assert.ok(bounds.width < 1200);
  assert.ok(bounds.height < 1800);
  assert.throws(()=>centerWindowInMonitor({x:Infinity,y:0,width:1200,height:700}));
});
test('refuser les commandes inconnues et ids invalides',()=>{
  assert.throws(()=>validateCommand({type:'runCommand',requestId:'abcd',windowId:10}));
  assert.throws(()=>validateCommand({type:'activateTab',requestId:'abcd',windowId:10,tabId:-1}));
  assert.doesNotThrow(()=>validateCommand({type:'moveTab',requestId:'abcd',windowId:10,tabId:11,monitor:{x:0,y:0,width:1080,height:1920}}));
});

test('PWA en fenêtre popup remonte parmi les onglets avec son favicon', () => {
  const w = [{id:77,type:'popup',incognito:false,left:0,top:0,width:800,height:900,tabs:[
    {id:91,title:'PWA SAV',active:true,url:'https://test.example/pwa'}
  ]}];
  const snapshot = makeSnapshot('chrome', w, new Map([[91,'PWA_BASE64']]));
  assert.equal(snapshot.windows.length,1);
  assert.equal(snapshot.windows[0].tabs[0].faviconPngBase64,'PWA_BASE64');
  assert.equal(snapshot.windows[0].tabs[0].title,'PWA SAV');
});


test('R9.9 : popup ne suffit jamais à prouver une PWA', () => {
  assert.equal(browserWindowKind({ type: 'popup' }), 'popup');
  const snapshot = makeSnapshot('chrome', [{
    id: 15, type: 'popup', left: 0, top: 0, width: 900, height: 900, focused: true,
    tabs: [{ id: 44, title: 'ChatGPT - Google Chrome', active: true }]
  }]);
  assert.equal(snapshot.windows[0].kind, 'popup');
  assert.ok(!('appLabel' in snapshot.windows[0]));
});
test('R9.9 : état minimisé explicite et pas de faux premier plan', () => {
  const snap = makeSnapshot('edge', [{id:1,type:'normal',focused:true,state:'minimized',tabs:[{id:2,active:true}]}]);
  assert.equal(snap.windows[0].state, 'minimized');
  assert.equal(snap.windows[0].focused, false);
});
test('R9.9 : commande expirée ou paramètres booléens invalides rejetés', () => {
  const command = {type:'touchTab',requestId:'fresh-99',tabId:2,windowId:1,
    monitor:{x:0,y:0,width:1920,height:1080},maximize:false,allowMinimize:true};
  assert.doesNotThrow(() => validateCommand(command));
  assert.throws(() => validateCommand({...command,deadlineUtcMs:Date.now()-1000}), /expirée/);
  assert.throws(() => validateCommand({...command,allowMinimize:'false'}), /invalide/);
  assert.throws(() => validateCommand({...command,maximize:'true'}), /invalide/);
});
