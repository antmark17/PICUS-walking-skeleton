/* PICUS G3 V23 — one-time, guarded refactor. No npm dependencies. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const crypto = require('node:crypto');
const { execFileSync } = require('node:child_process');
const root = path.resolve(__dirname, '..');
const base = 'src/main/resources/';
const staticPath = name => base + 'static/' + name;
const css = name => staticPath('css/' + name);
const js = name => staticPath('js/' + name);
const layout = base + 'templates/fragments/app-layout.html';
const login = base + 'templates/login.html';
const tests = 'src/test/java/it/picus/requests/web/';
const preview = tests + 'OptRequestsThymeleafRenderingTest.java';
const loginTest = tests + 'PicusLoginPageMvcTest.java';
const apply = process.argv.includes('--apply');
const checkOnly = !apply;
const read = file => fs.readFileSync(path.join(root, file), 'utf8').replace(/^\uFEFF/, '').replace(/\r\n/g, '\n');
const exists = file => fs.existsSync(path.join(root, file));
const digest = value => crypto.createHash('sha256').update(value, 'utf8').digest('hex');
const expected = {
  "src/main/resources/static/css/picus-banco-v6.css": "e7361e2839be729dd81ca9f270dfba6228fb6c9270561cf4f0d947903bb4ce2c",
  "src/main/resources/static/css/picus-buttons-v4.css": "2984cca45d28bd5d52b470eda6b66eda7117c59a8f76a809bea7a647d2afb625",
  "src/main/resources/static/css/picus-components-v3.css": "5814e7e6977150617685c9cdc1689273f17599f7de069b9580c33e508b798598",
  "src/main/resources/static/css/picus-login-shadcn-v2.css": "849f9ccd1cf323517b9b86229865e2da9e4ef9ff311c5c4a5faa923b8ddf0f42",
  "src/main/resources/static/css/picus-login.css": "a5e5a1af1a00ee3e43142cd2352c3fbe34702c7a1dc1668bc5cacd4386ee6b49",
  "src/main/resources/static/css/picus-motion-v5.css": "d4bdb8bd70b8899239a0019f95e48c9f9a7aa4a9c380f738f3b6e34d07c7ed90",
  "src/main/resources/static/css/picus-operator-v10.css": "31555a30ca6ec832fabd056a054e0395767efde13eec567557591757984b4b0e",
  "src/main/resources/static/css/picus-opt-v8.css": "5d88be19330a56be4a48456eec5c93b72b2fe73f7e4e95efb71500f42ee6d8df",
  "src/main/resources/static/css/picus-opt-v9.css": "2521eb37fdaa618d5291b2ddee71381b32024203bcaa459cd93130d009876a42",
  "src/main/resources/static/css/picus-precision-v7.css": "3d50a29913c625104c3ccb0430c727bed26f6020812863d060ff5397293b5dad",
  "src/main/resources/static/css/picus-shadcn.css": "486b0ec22420ea0853adac7d15574a72713ed329e227e6292aa311cbfb3d3401",
  "src/main/resources/static/css/picus-theme.css": "f808ee4614ae1695c8cec9d0f57951061fa6f8441c6e592fee1a4abb77f28297",
  "src/main/resources/static/css/picus-workflow-v11.css": "8051fd1db971c3c6f19e3d4c0d0806aa6ecddae86cd1a76c9eceb85212fee6d4",
  "src/main/resources/static/css/picus.css": "b9f4a76922088c3625ce33e7b25ab079961a60169015232bc15f080baf18fc38",
  "src/main/resources/static/js/picus-banco-v11.js": "e5eead8cb4887c4afa6e98dd1b5cd71267966bdadb05b497fa8ec19440cd2cca",
  "src/main/resources/static/js/picus-banco-v12.js": "bb612a9f48493dfa49df07dbef7c2bbef87bdd89fc0bb9df198ff185c41b6ee2",
  "src/main/resources/static/js/picus-banco-v6.js": "0048990400a6413a70b4f2d22b1960605802a6a6196c6d9466c6207b597436dc",
  "src/main/resources/static/js/picus-banco.js": "765ebaeb634fc0f92705b18c92e95bb50a639873e13d60e68fd81ada15c739f7",
  "src/main/resources/static/js/picus-components-v3.js": "6fad8bc38b9f7f61361c3256f1e22c55a86321998f48121315bcca790b415d2d",
  "src/main/resources/static/js/picus-components-v5.js": "bdcb7e77e636818b43cfacd3d054b1a483ecab2044cea6e6a4e7c9b199bb0d72",
  "src/main/resources/static/js/picus-layout.js": "a436e20dee3d2fdd0edd0ae4c60f008cf65aeaa62d900d2ae9a8b3ee47c533bc",
  "src/main/resources/static/js/picus-login-shadcn-v2.js": "a8fd5cde034c6cd69053363bc599ac57c2ee22b4ee09d5693719037e3673a090",
  "src/main/resources/static/js/picus-login.js": "f81a292665406bf2cfd1933ff504f0e40c3b08edc0ac981f842ec03a543fe0bb",
  "src/main/resources/static/js/picus-operator-v10.js": "1ea3ef0d9042118226f1eb76aa65041826692364810c1f3dedba47ad7e99af66",
  "src/main/resources/static/js/picus-opt-measures.js": "a1dca1dbdd288e13051fc84b4db719933c434a1b18e63c76912675e2e8e9e49e",
  "src/main/resources/static/js/picus-opt-requests.js": "bc32aecdaa6f7099ccd28dd63e2a45b09a940f7608d1395d1ab2e0695e617ed9",
  "src/main/resources/static/js/picus-opt-v8.js": "2acb778b47ab8201a202ca0fbd22dc573ddb24a82264aa9d7d12877715fdf4c2",
  "src/main/resources/static/js/picus-reports.js": "5e4eed16b2b44857ff419a082559a426c07deeb6a09d84950a66943882d3a177",
  "src/main/resources/static/js/picus-theme.js": "7bfd3a13a20a055345872d22a39ffd8f3f4b5e3bb1a850fcd5e99f47ff7c5a6e"
};
const expectedHeads = {
  "src/main/resources/templates/fragments/app-layout.html": "ae3b952e302a450e868708308c64d488c290c7ea7113a50e8ddd0b341e58736c",
  "src/main/resources/templates/login.html": "d2f18f855c7b12d6e7b7de04869ce1131e14a6baaa9b7c70b3c43c95f25689ba"
};
const changes = new Map(), removals = new Set();
function assert(condition, message) { if (!condition) throw new Error(message); }
function replaceOnce(text, from, to, label) {
  assert(text.split(from).length === 2, 'Riferimento non univoco: ' + label);
  return text.replace(from, to);
}
function stage(file, content) { changes.set(file, content); }
function retire(file) { removals.add(file); }
function section(label, content) { return '/* --- ' + label + ' --- */\n' + content.trimEnd() + '\n'; }
function merge(parts) { return parts.map(([label, file]) => section(label, read(file))).join('\n'); }
function rename(from, to) { stage(to, read(from)); retire(from); }
function walk(dir) { return fs.readdirSync(path.join(root, dir), {withFileTypes:true}).flatMap(e => e.isDirectory() ? walk(dir+'/'+e.name) : [dir+'/'+e.name]); }
function headOf(text) { const result = text.match(/<head>[\s\S]*?<\/head>/); assert(result, 'Head mancante'); return result[0]; }
function removeTag(text, filename, kind) {
  const tags = [...text.matchAll(kind === 'link' ? /<link\b[^>]*>/g : /<script\b[^>]*><\/script>/g)];
  const matches = tags.filter(m => m[0].includes('/' + filename + '"') || m[0].includes('/' + filename + '}"'));
  assert(matches.length === 1, 'Tag non univoco: ' + filename);
  const tag = matches[0][0];
  return text.replace(new RegExp('^ *' + tag.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '\\n', 'm'), '');
}
function main() {
  assert(process.argv.slice(2).every(a=>a==='--apply'||a==='--check'), 'Usa --check oppure --apply');
  const branch = execFileSync('git',['branch','--show-current'],{cwd:root,encoding:'utf8'}).trim();
  assert(branch==='feature/g3-frontend-finalization', 'Branch inatteso: '+branch+'. Non modificare la base condivisa.');
  const mismatches = Object.entries(expected).filter(([f,h])=>!exists(f)||digest(read(f))!==h).map(([f])=>f);
  assert(!mismatches.length, 'Sorgenti diversi dalla V22 verificata (nessuna modifica):\n'+mismatches.join('\n'));
  for (const [f,h] of Object.entries(expectedHeads)) assert(digest(headOf(read(f)))===h,'Head diverso dalla V22: '+f+' (nessuna modifica).');
  // CSS: preserve exact cascade, including the old @import location and the font link.
  const theme = read(css('picus-theme.css'));
  const importLine = '@import url("picus-shadcn.css");';
  assert(theme.startsWith(importLine), 'Import del tema inatteso');
  stage(css('picus.css'), merge([['Base e layout',css('picus.css')],['Token e primitive shadcn',css('picus-shadcn.css')]])+'\n'+section('Tema applicativo e intestazioni',theme.slice(importLine.length).trimStart())+'\n'+section('Componenti condivisi',read(css('picus-components-v3.css'))));
  stage(css('picus-pages.css'), merge([['Workflow e dialog',css('picus-banco-v6.css')],['Spaziature e stati',css('picus-precision-v7.css')],['Appuntamenti, rendicontazione e profilo',css('picus-operator-v10.css')]]));
  for(const name of ['picus-shadcn.css','picus-theme.css','picus-components-v3.css','picus-banco-v6.css','picus-precision-v7.css','picus-operator-v10.css','picus-opt-v8.css']) retire(css(name));
  for(const [oldName,newName] of [['picus-buttons-v4.css','picus-buttons.css'],['picus-motion-v5.css','picus-motion.css'],['picus-opt-v9.css','picus-opt.css'],['picus-workflow-v11.css','picus-banco.css'],['picus-login-shadcn-v2.css','picus-login.css']]) rename(css(oldName),css(newName));
  // Only scripts that were loaded with identical conditions are merged.
  stage(js('picus-layout.js'), read(js('picus-components-v5.js')).trimEnd()+'\n;\n'+read(js('picus-layout.js')));
  stage(js('picus-banco.js'), read(js('picus-banco.js')).trimEnd()+'\n;\n'+read(js('picus-banco-v12.js')));
  for(const name of ['picus-components-v5.js','picus-components-v3.js','picus-banco-v6.js','picus-banco-v11.js','picus-banco-v12.js']) retire(js(name));
  for(const [oldName,newName] of [['picus-opt-v8.js','picus-opt.js'],['picus-operator-v10.js','picus-report-filters.js'],['picus-login-shadcn-v2.js','picus-login.js']]) rename(js(oldName),js(newName));
  let l = read(layout), h = headOf(l), nh = h;
  for(const name of ['picus-theme.css','picus-components-v3.css','picus-precision-v7.css','picus-operator-v10.css']) nh=removeTag(nh,name,'link');
  for(const name of ['picus-components-v5.js','picus-banco-v12.js']) nh=removeTag(nh,name,'script');
  for(const [a,b] of [['picus-buttons-v4.css','picus-buttons.css'],['picus-motion-v5.css','picus-motion.css'],['picus-banco-v6.css','picus-pages.css'],['picus-opt-v9.css','picus-opt.css'],['picus-workflow-v11.css','picus-banco.css'],['picus-opt-v8.js','picus-opt.js'],['picus-operator-v10.js','picus-report-filters.js']]) nh=nh.replaceAll(a,b);
  stage(layout,replaceOnce(l,h,nh,layout));
  let lg=read(login), lh=headOf(lg), nlh=lh;
  for(const [a,b] of [['picus-login-shadcn-v2.css','picus-login.css'],['picus-login-shadcn-v2.js','picus-login.js'],['picus-buttons-v4.css','picus-buttons.css'],['picus-motion-v5.css','picus-motion.css']]) nlh=nlh.replaceAll(a,b);
  stage(login,replaceOnce(lg,lh,nlh,login));
  let p=read(preview);
  p=replaceOnce(p,'List.of("picus.css", "picus-shadcn.css", "picus-theme.css", "picus-components-v3.css", "picus-buttons-v4.css", "picus-motion-v5.css", "picus-banco-v6.css", "picus-precision-v7.css", "picus-opt-v8.css")','List.of("picus.css", "picus-buttons.css", "picus-motion.css", "picus-pages.css", "picus-opt.css")',preview);
  p=replaceOnce(p,'        copiaRisorsaStatica(cartella, "js/picus-components-v5.js");\n','',preview).replaceAll('js/picus-opt-v8.js','js/picus-opt.js');
  stage(preview,p);
  stage(loginTest,read(loginTest).replaceAll('picus-login-shadcn-v2.css','picus-login.css').replaceAll('picus-login-shadcn-v2.js','picus-login.js'));
  for(const f of changes.keys()) assert(!removals.has(f),'Conflitto '+f);
  // Refuse to overwrite unexpected new assets; check all live references after the proposed changes.
  for(const f of changes.keys()) assert(!exists(f)||Object.hasOwn(expected,f)||[layout,login,preview,loginTest].includes(f),'File gia esistente: '+f);
  const retiredNames=[...removals].map(f=>path.basename(f));
  const candidates = [...walk('src/main'),...walk('src/test'),...changes.keys()];
  for(const f of new Set(candidates)) {
    if(removals.has(f)||!(/\.(html|java|css|js|properties|ya?ml|xml)$/.test(f))) continue;
    const text=changes.get(f)??read(f);
    for(const n of retiredNames) assert(!text.includes(n),'Riferimento ancora attivo a '+n+' in '+f);
  }
  // Syntax check new JS before touching the repository.
  for (const [f,value] of changes) if(f.endsWith('.js')) execFileSync(process.execPath,['--check','--input-type=commonjs'],{input:value,stdio:['pipe','pipe','pipe']});
  console.log('V23: '+changes.size+' file aggiornati/creati; '+removals.size+' file obsoleti da rimuovere.');
  if(checkOnly){console.log('CHECK OK. Nessuna modifica. Riesegui con --apply.');return;}
  const backup=fs.mkdtempSync(path.join(os.tmpdir(),'picus-g3-v23-'));
  const affected=[...new Set([...changes.keys(),...removals])];
  const originals=new Set(affected.filter(exists));
  for(const f of originals){const dest=path.join(backup,f);fs.mkdirSync(path.dirname(dest),{recursive:true});fs.copyFileSync(path.join(root,f),dest);}
  fs.writeFileSync(path.join(backup,'manifest.json'),JSON.stringify({root,originals:[...originals],created:affected.filter(f=>!originals.has(f))},null,2));
  try {for(const [f,value] of changes){fs.mkdirSync(path.dirname(path.join(root,f)),{recursive:true});fs.writeFileSync(path.join(root,f),value,'utf8');}for(const f of removals)fs.unlinkSync(path.join(root,f));}
  catch(error){for(const f of affected){if(originals.has(f))fs.copyFileSync(path.join(backup,f),path.join(root,f));else fs.rmSync(path.join(root,f),{force:true});}throw error;}
  console.log('APPLY OK. Backup dei file interessati: '+backup);
  console.log('Esegui .\\mvnw.cmd clean verify. Nessun commit o push effettuato.');
}
try {main();}catch(e){console.error(e.message);process.exitCode=1;}
