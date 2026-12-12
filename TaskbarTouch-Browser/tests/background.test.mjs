import test from 'node:test';
import assert from 'node:assert/strict';

class Hook {
  callbacks=[];
  addListener(cb) { this.callbacks.push(cb); }
  fire(...args) { for(const f of this.callbacks) f(...args); }
}
const sent=[];
const hostPort={
  onMessage:new Hook(), onDisconnect:new Hook(),
  postMessage(msg){sent.push(msg)}, disconnect(){ this.onDisconnect.fire(); }
};
const events={};
for(const name of ['onInstalled','onStartup','onMessage']) events[name]=new Hook();
const tabEvents={};
for(const name of ['onCreated','onRemoved','onActivated','onUpdated','onMoved','onAttached','onDetached','onReplaced']) tabEvents[name]=new Hook();
const winEvents={};
for(const name of ['onCreated','onRemoved','onFocusChanged','onBoundsChanged']) winEvents[name]=new Hook();
let badges=[];
const chrome={
  runtime:{ id:'abcdefghijklmnopabcdefghijklmnop', lastError:null, getManifest:()=>({version:'0.4.2'}),
    connectNative(name){assert.equal(name,'com.taskbartouch.bridge'); queueMicrotask(()=>hostPort.onMessage.fire({type:'hello',protocol:1,agent:'Taskbar Touch'})); return hostPort;},
    onInstalled:events.onInstalled,onStartup:events.onStartup,onMessage:events.onMessage,
    getURL(path){return 'chrome-extension://abcdefghijklmnopabcdefghijklmnop'+path}
  },
  storage:{session:{ async get(){return {taskbarTouchBrowserSession:"a".repeat(32)}}, async set(){} },local:{async get(){return {enabled:true,browserOverride:'chrome'}},async set(){}}},
  action:{async setBadgeText(v){badges.push(v.text)}, async setBadgeBackgroundColor(){}},
  alarms:{onAlarm:new Hook(),async clear(){},async create(){}},
  tabs:{...tabEvents,
    async get(id){return {id,windowId:13}},async update(id,data){return{id,windowId:13,...data}}
  },
  windows:{...winEvents,
    async getAll(){return [{id:13,type:'normal',left:0,top:0,width:1600,height:900,focused:true,
      tabs:[{id:34,title:'Extranet SAV',active:true,windowId:13}]}];},
    async get(id){return{id,state:'normal'}},async update(id,data){return{id,...data}},
    async create(data){return{id:51,...data}}
  }
};
globalThis.chrome=chrome;

test('service worker MV3 : handshake, snapshot, commande de tab',async()=>{
  await import('../src/background.js?test=1');
  await new Promise(resolve=>setTimeout(resolve,370));
  assert.ok(sent.some(m=>m.type==='hello'&&m.browser==='chrome'));
  const snap=sent.find(m=>m.type==='snapshot');
  assert.ok(snap,'snapshot absent');
  assert.equal(snap.windows[0].tabs[0].title,'Extranet SAV');
  hostPort.onMessage.fire({type:'activateTab',requestId:'abcdabcd',tabId:34,windowId:13});
  await new Promise(resolve=>setTimeout(resolve,25));
  assert.ok(sent.some(m=>m.type==='result'&&m.requestId==='abcdabcd'&&m.success));
  assert.ok(badges.includes('ON'));
});

test('R10.2 live capability probe responds without invoking any window command',async()=>{
 const before=sent.filter(x=>x.type==='result').length;
 hostPort.onMessage.fire({type:'capabilitiesRequest',probeId:'b'.repeat(32)});
 await new Promise(resolve=>setTimeout(resolve,10));
 const reply=sent.find(x=>x.type==='capabilities'&&x.probeId==='b'.repeat(32));
 assert.ok(reply);assert.equal(reply.version,'0.4.2');assert.ok(reply.capabilities.includes('layoutTab'));
 assert.equal(sent.filter(x=>x.type==='result').length,before);
});
test('R10.2 malformed probe ignored',async()=>{
 const n=sent.filter(x=>x.type==='capabilities').length;
 hostPort.onMessage.fire({type:'capabilitiesRequest',probeId:'arbitrary'});
 await new Promise(resolve=>setTimeout(resolve,10));
 assert.equal(sent.filter(x=>x.type==='capabilities').length,n);
});
