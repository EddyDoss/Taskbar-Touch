import test from 'node:test';
import assert from 'node:assert/strict';
import { WindowCommandQueue } from '../src/command-queue.mjs';
import { browserSessionId } from '../src/session-identity.mjs';
import { createHash } from 'node:crypto';
import fs from 'node:fs';

const tick=()=>new Promise(r=>setTimeout(r,0));
test('R9.9 : FIFO même parent, autres fenêtres indépendantes',async()=>{
  const q=new WindowCommandQueue(); const steps=[]; let release;
  const gate=new Promise(r=>release=r);
  const a=q.run(1,async()=>{steps.push('A start');await gate;steps.push('A end');});
  const b=q.run(1,async()=>{steps.push('B');});
  const c=q.run(2,async()=>{steps.push('C');});
  await c; assert.deepEqual(steps,['A start','C']);
  release(); await Promise.all([a,b]); assert.deepEqual(steps,['A start','C','A end','B']);
});
test('R9.9 : échec ne bloque pas le prochain ordre du parent',async()=>{
  const q=new WindowCommandQueue(); const a=q.run(1,async()=>{throw Error('fenêtre fermée')});
  const b=q.run(1,async()=>42); await assert.rejects(a); assert.equal(await b,42);
});
test('R9.9 : file bornée, libération après traitement',async()=>{
  const q=new WindowCommandQueue(1); let release; const gate=new Promise(r=>release=r);
  const a=q.run(1,()=>gate); await assert.rejects(q.run(2,()=>1),/attente/);
  release();await a;await tick(); assert.equal(await q.run(2,()=>2),2);
});
test('R9.9 : identité stable dans la session, différente après redémarrage navigateur',async()=>{
  const data={};const store={async get(){return {...data}},async set(v){Object.assign(data,v)}};
  const a=await browserSessionId(store,()=> 'a'.repeat(32));
  const b=await browserSessionId(store,()=> 'b'.repeat(32));
  assert.equal(a,b);delete data.taskbarTouchBrowserSession;
  assert.notEqual(await browserSessionId(store,()=> 'b'.repeat(32)),a);
});
test('R9.9 : session corrompue remplacée, refus de générateur invalide',async()=>{
  const store={async get(){return {taskbarTouchBrowserSession:'null'}},async set(){}};
  assert.equal(await browserSessionId(store,()=> 'c'.repeat(32)),'c'.repeat(32));
  await assert.rejects(browserSessionId(store,()=> 'bad'),/indisponible/);
});
test('R9.9 : ID public stable calculé depuis la clé et partagé avec agent',()=>{
  const manifest=JSON.parse(fs.readFileSync(new URL('../manifest.json',import.meta.url),'utf8'));
  const digest=createHash('sha256').update(Buffer.from(manifest.key,'base64')).digest().subarray(0,16);
  const id=[...digest].map(b=>String.fromCharCode(97+(b>>4),97+(b&15))).join('');
  assert.equal(id,'ldhocjaoghajoalahkgkbifoheghdnig');
  const cs=fs.readFileSync(new URL('../../TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/Browser/BundledExtension.cs',import.meta.url),'utf8');
  assert.ok(cs.includes(id));assert.ok(cs.includes(manifest.key));
});
