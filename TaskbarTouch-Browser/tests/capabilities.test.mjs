import test from 'node:test';
import assert from 'node:assert/strict';
import {CAPABILITIES,capabilityInfo} from '../src/capabilities.mjs';
import {executeCommand} from '../src/commands.mjs';
import {validateCommand} from '../src/protocol.mjs';

test('R10.2 actual runtime version and exact extension ID are announced',()=>{
 const result=capabilityInfo({id:'a'.repeat(32),getManifest:()=>({version:'0.4.2'})});
 assert.equal(result.version,'0.4.2');assert.equal(result.extensionId,'a'.repeat(32));
 assert.ok(result.capabilities.includes('touchTab'));assert.ok(result.capabilities.includes('touchModes'));
});
test('R10.2 missing runtime version remains unknown, not an invented old version',()=>{
 assert.equal(capabilityInfo({id:'x'}).version,'');
 assert.equal(capabilityInfo({getManifest(){throw Error('unavailable')}}).version,'');
});
test('R10.2 capability list is immutable, exported values are independent',()=>{
 const x=capabilityInfo({id:'x'});x.capabilities.length=0;
 assert.ok(Object.isFrozen(CAPABILITIES));assert.ok(capabilityInfo({id:'x'}).capabilities.length>5);
});
test('R10.2 each announced command is accepted by the actual command validator',()=>{
 const nonCommands=new Set(['optionalFavorite','touchModes','windowState','sessionIdentity']);
 for(const type of CAPABILITIES.filter(x=>!nonCommands.has(x))) {
  assert.doesNotThrow(()=>validateCommand({type,requestId:'cap-check',tabId:4,windowId:2,
    monitor:{x:0,y:0,width:1920,height:1080},layout:'left'}));
 }
});
test('R10.2 stale tab produces specific TAB_UNAVAILABLE, never upgrade advice',async()=>{
 const api={tabs:{async get(){throw Error('No tab')}}};
 await assert.rejects(executeCommand({type:'activateTab',requestId:'tab-gone',tabId:4,windowId:2},api),
   error=>error.code==='TAB_UNAVAILABLE');
});
test('R10.2 moved tab produces specific code and does not act on old parent',async()=>{
 const api={tabs:{async get(){return {id:4,windowId:7}}},windows:{async update(){throw Error('MUST NOT RUN')}}};
 await assert.rejects(executeCommand({type:'activateTab',requestId:'tab-moved',tabId:4,windowId:2},api),
   error=>error.code==='TAB_UNAVAILABLE');
});
