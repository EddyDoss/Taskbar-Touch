import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const json=JSON.parse(fs.readFileSync(path.join(root,'manifest.json'),'utf-8'));
test('manifest MV3 décompressé dans le dossier racine',()=>{
 assert.equal(json.manifest_version,3);
 assert.equal(json.background.type,'module');
 assert.ok(json.permissions.includes('nativeMessaging'));
 assert.ok(json.permissions.includes('tabs'));
 assert.ok(!json.permissions.includes('windows')); // chrome.windows ne nécessite pas cette permission.
 assert.ok(!('host_permissions' in json));
 assert.ok(!('content_scripts' in json));
 for (const file of [json.background.service_worker,json.action.default_popup, ...Object.values(json.icons)]) {
   assert.ok(fs.existsSync(path.join(root,file)),file);
 }
});
