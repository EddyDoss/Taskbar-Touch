import test from 'node:test';
import assert from 'node:assert/strict';
import { warmIcons, peekIcon } from '../src/favicon.mjs';

function wait(ms) { return new Promise(resolve => setTimeout(resolve, ms)); }

test('favicon prêt déclenche un snapshot avant la fin du chargement des autres', async () => {
  const save = { chrome: globalThis.chrome, fetch: globalThis.fetch,
    createImageBitmap: globalThis.createImageBitmap, OffscreenCanvas: globalThis.OffscreenCanvas };
  try {
    globalThis.chrome = {runtime:{ getURL:p=>'chrome-extension://abcdefghijklmnopabcdefghijklmnop'+p }};
    globalThis.fetch = async url => {
      if (!url.searchParams.get('pageUrl').includes('first')) await wait(85);
      return {ok:true, blob:async()=>({size:4})};
    };
    globalThis.createImageBitmap = async () => ({close(){}});
    globalThis.OffscreenCanvas = class {
      getContext(){return {clearRect(){},drawImage(){}};}
      async convertToBlob(){return {size:4, arrayBuffer:async()=>new Uint8Array([1,2,3,4]).buffer};}
    };
    let calls=0;
    const tabs = [
      {id:1,url:'https://first.example.test',favIconUrl:'https://first.example.test/icon.png'},
      {id:2,url:'https://second.example.test',favIconUrl:'https://second.example.test/icon.png'},
      {id:3,url:'https://third.example.test',favIconUrl:'https://third.example.test/icon.png'}
    ];
    const running = warmIcons(tabs,()=>{calls++});
    await wait(20);
    assert.ok(calls>=1,'Le premier favicon doit avertir avant les plus lents');
    assert.ok(peekIcon(tabs[0]),'L’icône disponible est en cache');
    assert.equal(peekIcon(tabs[1]),null);
    await running;
    assert.ok(peekIcon(tabs[2]));
    assert.ok(calls>=2,'Le dernier lot est aussi signalé');
  } finally {
    for(const [name,value] of Object.entries(save)) {
      if (value === undefined) delete globalThis[name]; else globalThis[name]=value;
    }
  }
});
