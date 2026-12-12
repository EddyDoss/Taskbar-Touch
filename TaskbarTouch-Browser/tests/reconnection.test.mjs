import test from 'node:test';
import assert from 'node:assert/strict';
class Hook { callbacks=[]; addListener(cb){this.callbacks.push(cb);} fire(...xs){for(const cb of this.callbacks) cb(...xs);} }
const wait = () => new Promise(r => setTimeout(r, 8));
function environment({throwConnect=false}={}) {
  const ports=[], alarms=[], session={}; let blockGet=null; let tabReads=0;
  const api={
    runtime:{id:'abcdefghijklmnopabcdefghijklmnop',onInstalled:new Hook(),onStartup:new Hook(),onMessage:new Hook(),
      getURL:p=>'chrome-extension://abcdefghijklmnopabcdefghijklmnop/'+p,
      connectNative(){
        if(throwConnect) throw Error('native host unavailable');
        const port={sent:[],onMessage:new Hook(),onDisconnect:new Hook(),
          postMessage(m){this.sent.push(m)},disconnect(){this.onDisconnect.fire()}};
        ports.push(port);
        queueMicrotask(()=>port.onMessage.fire({type:'hello',protocol:1,agent:'Test R99'}));
        return port;
      }},
    storage:{local:{async get(){return {enabled:true,browserOverride:'chrome'}},async set(){}},
      session:{async get(){return {...session}},async set(v){Object.assign(session,v)}}},
    action:{async setBadgeText(){},async setBadgeBackgroundColor(){}},
    alarms:{onAlarm:new Hook(),async clear(){},async create(name,o){alarms.push([name,o])}},
    windows:{async getAll(){return []},async get(id){return {id,state:'normal'}},async update(id,m){return{id,...m}}},
    tabs:{async get(id){tabReads++;if(blockGet)await blockGet;return {id,windowId:13}},async update(id,m){return{id,...m}}}
  };
  async function popup(message) {
    return await new Promise(resolve=>api.runtime.onMessage.callbacks[0](message,{id:api.runtime.id},resolve));
  }
  return {api,ports,alarms,popup,block(promise){blockGet=promise},reads:()=>tabReads};
}
test('R9.9 : reconnecter conserve session et empêche résultat/ordre ancien de passer au nouveau port',async()=>{
  const env=environment();globalThis.chrome=env.api;
  await import('../src/background.js?reconnect-r99');await wait();
  const old=env.ports[0];assert.ok(old);const session=old.sent.find(m=>m.type==='hello').sessionId;
  let release;env.block(new Promise(r=>release=r));
  old.onMessage.fire({type:'activateTab',requestId:'old-running',tabId:34,windowId:13});
  old.onMessage.fire({type:'activateTab',requestId:'old-queued',tabId:35,windowId:13});
  await wait();await env.popup({type:'reconnect'});await wait();
  const fresh=env.ports[1];assert.ok(fresh);
  assert.equal(fresh.sent.find(m=>m.type==='hello').sessionId,session);
  release();await wait();
  assert.equal(env.reads(),1,'La commande en file de l’ancien port ne doit pas commencer');
  assert.ok(!fresh.sent.some(m=>m.type==='result' && m.requestId.startsWith('old-')));
  await env.popup({type:'setSettings',enabled:false});
});
test('R9.9 : échec synchrone de connectNative programme réellement une reconnexion',async()=>{
  const env=environment({throwConnect:true});globalThis.chrome=env.api;
  await import('../src/background.js?retry-r99');await wait();
  assert.ok(env.alarms.some(([name])=>name==='taskbartouch.native.reconnect'));
  await env.popup({type:'setSettings',enabled:false});
});

test('R10.2 obsolete native port cannot request a capability reply on the new connection',async()=>{
 const env=environment();globalThis.chrome=env.api;
 await import('../src/background.js?capability-isolation-r102');await wait();
 const old=env.ports[0];await env.popup({type:'reconnect'});await wait();
 const fresh=env.ports[1];const probeId='d'.repeat(32);
 old.onMessage.fire({type:'capabilitiesRequest',probeId});await wait();
 assert.ok(!fresh.sent.some(x=>x.probeId===probeId));
 fresh.onMessage.fire({type:'capabilitiesRequest',probeId});await wait();
 assert.ok(fresh.sent.some(x=>x.type==='capabilities'&&x.probeId===probeId));
 await env.popup({type:'setSettings',enabled:false});
});
