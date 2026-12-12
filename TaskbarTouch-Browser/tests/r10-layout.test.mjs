import test from 'node:test';
import assert from 'node:assert/strict';
import { executeCommand } from '../src/commands.mjs';
import { validateCommand } from '../src/protocol.mjs';
import fs from 'node:fs';
function environment(state={}) {
 const ops=[];const tab={id:7,windowId:10,active:true};const win={id:10,focused:true,state:'normal',left:500,top:100,width:800,height:600,...state};
 const api={tabs:{async get(){return {...tab}},async update(id,values){ops.push(['tab',id,values]);Object.assign(tab,values);return {...tab}}},
 windows:{async get(){return {...win}},async update(id,values){ops.push(['win',id,values]);Object.assign(win,values);return {...win}},async create(){throw Error('DETACH FORBIDDEN')} }};
 return {api,ops,win,tab};
}
const base={requestId:'test-r10',tabId:7,windowId:10};
const monitor={x:-1921,y:-1080,width:1921,height:1081};
for(const layout of ['left','right','top','bottom'])test(`R10 layout ${layout}: correct rectangle and same parent`,async()=>{
 const e=environment({state:'maximized'});
 await executeCommand({...base,type:'layoutTab',layout,monitor},e.api);
 const width=Math.floor(monitor.width/2),height=Math.floor(monitor.height/2);
 const x=layout==='right'?monitor.x+width:monitor.x;
 const y=layout==='bottom'?monitor.y+height:monitor.y;
 assert.equal(e.win.left,x);assert.equal(e.win.top,y);
 assert.equal(e.win.width,layout==='left'?width:layout==='right'?monitor.width-width:monitor.width);
 assert.equal(e.win.height,layout==='top'?height:layout==='bottom'?monitor.height-height:monitor.height);
 assert.equal(e.tab.windowId,10);assert.ok(e.ops.every(o=>o[1]===7||o[1]===10));
});
test('R10: no favourite activates in place, without writing geometry',async()=>{
 const e=environment({focused:false,state:'minimized'});
 await executeCommand({...base,type:'touchTab',monitor:null,maximize:false,allowMinimize:true},e.api);
 assert.equal(e.win.left,500);assert.equal(e.win.top,100);assert.equal(e.win.state,'normal');assert.equal(e.win.focused,true);
 assert.ok(!e.ops.some(o=>Object.hasOwn(o[2],'left')));
});
test('R10: active without favourite minimizes only its parent',async()=>{
 const e=environment();await executeCommand({...base,type:'touchTab',monitor:null,allowMinimize:true},e.api);
 assert.equal(e.win.state,'minimized');assert.equal(e.tab.windowId,10);
});
test('R10: direct mode maximizes active normal window then minimizes on next single tap',async()=>{
 const e=environment();const cmd={...base,type:'touchTab',monitor:null,maximize:true,directMaximize:true,allowMinimize:true};
 await executeCommand(cmd,e.api);assert.equal(e.win.state,'maximized');await executeCommand(cmd,e.api);assert.equal(e.win.state,'minimized');
});
test('R10: double tap toggles maximize and never minimizes',async()=>{
 const e=environment();const cmd={...base,type:'touchTab',monitor:null,maximize:true,toggleMaximize:true,allowMinimize:false};
 await executeCommand(cmd,e.api);assert.equal(e.win.state,'maximized');await executeCommand(cmd,e.api);assert.equal(e.win.state,'normal');
});
test('R10: explicit target never minimizes and preserves parent',async()=>{
 const e=environment({state:'maximized'});
 await executeCommand({...base,type:'touchTab',monitor,maximize:false,allowMinimize:false},e.api);
 assert.equal(e.win.state,'maximized');assert.equal(e.tab.windowId,10);assert.ok(e.win.left>=monitor.x);
});
test('R10: reject invented layout, malformed flags and closed parent',async()=>{
 assert.throws(()=>validateCommand({...base,type:'layoutTab',layout:'execute',monitor}));
 assert.throws(()=>validateCommand({...base,type:'touchTab',directMaximize:'true'}));
 assert.throws(()=>validateCommand({...base,type:'touchTab',toggleMaximize:1}));
 const e=environment();e.tab.windowId=11;
 await assert.rejects(executeCommand({...base,type:'layoutTab',layout:'left',monitor},e.api),/déplacé/);
});
test('R10: FR and EN extension locales have identical, nonempty keys',()=>{
 const read=l=>JSON.parse(fs.readFileSync(new URL(`../_locales/${l}/messages.json`,import.meta.url),'utf8'));
 const fr=read('fr'),en=read('en');assert.deepEqual(Object.keys(fr).sort(),Object.keys(en).sort());
 for(const [k,v]of Object.entries(fr)){assert.ok(v.message.trim(),k);assert.ok(en[k].message.trim(),k);}
 const manifest=JSON.parse(fs.readFileSync(new URL('../manifest.json',import.meta.url),'utf8'));
 assert.equal(manifest.default_locale,'fr');assert.equal(manifest.name,'__MSG_name__');
});

// Both dimensions matter: some apps/browser windows reject a requested half-height.
test('R10: a constrained height is reported rather than a false layout success', async()=>{
 const e=environment();const original=e.api.windows.update;
 e.api.windows.update=async(id,values)=>{
   const result=await original(id,values);
   return Object.hasOwn(values,'height')?{...result,height:values.height+100}:result;
 };
 await assert.rejects(executeCommand({...base,type:'layoutTab',layout:'top',monitor},e.api),/taille minimale/);
 assert.equal(e.tab.windowId,10);
});

// A translated manifest cannot load if its locale directory is omitted by the Windows packager.
test('R10: the extension packaging script includes its locale resources',()=>{
 const script=fs.readFileSync(new URL('../scripts/EMPAQUETER-EXTENSION.ps1',import.meta.url),'utf8');
 assert.match(script,/'_locales'/);
});
