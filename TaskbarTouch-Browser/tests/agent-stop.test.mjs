import test from 'node:test';
import assert from 'node:assert/strict';
class Hook { callbacks=[];addListener(f){this.callbacks.push(f)};fire(...a){for(const f of this.callbacks) f(...a)} }
const wait=()=>new Promise(r=>setTimeout(r,12));
let seq=0;
function env(session={}) {
 const ports=[];
 const api={
  runtime:{id:'ldhocjaoghajoalahkgkbifoheghdnig',onInstalled:new Hook(),onStartup:new Hook(),onMessage:new Hook(),
   getURL:p=>'chrome-extension://ldhocjaoghajoalahkgkbifoheghdnig/'+p,
   getManifest:()=>({version:'0.4.2.1'}),
   connectNative(){const port={sent:[],onMessage:new Hook(),onDisconnect:new Hook(),postMessage(m){this.sent.push(m)},disconnect(){this.onDisconnect.fire()}};
    ports.push(port);queueMicrotask(()=>port.onMessage.fire({type:'hello',protocol:1,agent:'HF1'}));return port;}
  },
  storage:{local:{async get(){return {enabled:true,browserOverride:'chrome'}},async set(){}},
   session:{async get(){return {...session}},async set(m){Object.assign(session,m)}}},
  alarms:{onAlarm:new Hook(),async clear(){},async create(){}},
  action:{async setBadgeText(){},async setBadgeBackgroundColor(){}},
  windows:{async getAll(){return []}},tabs:{}
 };
 return {api,ports,session,popup:msg=>new Promise(resolve=>api.runtime.onMessage.callbacks[0](msg,{id:api.runtime.id},resolve))};
}
async function load(e){globalThis.chrome=e.api;await import('../src/background.js?stop-hf1-'+(++seq));await wait();}
for(const reason of ['user-quit','disconnected','not-running']) {
 test('HF1: '+reason+' pauses automatic host spawning, explicit reconnect resumes',async()=>{
  const e=env();await load(e);assert.equal(e.ports.length,1);
  e.ports[0].onMessage.fire({type:'agentStopped',protocol:1,reason});await wait();
  const paused=await e.popup({type:'getStatus'});assert.equal(paused.agentPaused,true);assert.equal(paused.connected,false);assert.equal(paused.tabs,0);
  for(let i=0;i<3;i++){e.api.alarms.onAlarm.fire({name:'taskbartouch.native.reconnect'});e.api.alarms.onAlarm.fire({name:'taskbartouch.native.check'});}
  await wait();assert.equal(e.ports.length,1,'No native process repeatedly started after stop');
  assert.equal(e.session.taskbarAgentPaused,true);
  await e.popup({type:'reconnect'});await wait();assert.equal(e.ports.length,2);assert.equal((await e.popup({type:'getStatus'})).connected,true);
  assert.equal(e.session.taskbarAgentPaused,false);
  await e.popup({type:'setSettings',enabled:false});
 });
}
test('HF1: stopped flag survives MV3 worker restart without silently disabling extension',async()=>{
 const e=env({taskbarAgentPaused:true});await load(e);assert.equal(e.ports.length,0);
 const status=await e.popup({type:'getStatus'});assert.equal(status.agentPaused,true);assert.equal(status.enabled,true);
 await e.popup({type:'reconnect'});await wait();assert.equal(e.ports.length,1);
 await e.popup({type:'setSettings',enabled:false});
});
test('HF1: an obsolete port cannot pause a newer connection',async()=>{
 const e=env();await load(e);const old=e.ports[0];await e.popup({type:'reconnect'});await wait();
 old.onMessage.fire({type:'agentStopped',protocol:1,reason:'user-quit'});await wait();
 const state=await e.popup({type:'getStatus'});assert.equal(state.connected,true);assert.equal(state.agentPaused,false);
 await e.popup({type:'setSettings',enabled:false});
});
test('HF1: malformed stop messages do not pause the connection',async()=>{
 const e=env();await load(e);e.ports[0].onMessage.fire({type:'agentStopped',protocol:9});await wait();
 assert.equal((await e.popup({type:'getStatus'})).connected,true);
 await e.popup({type:'setSettings',enabled:false});
});
