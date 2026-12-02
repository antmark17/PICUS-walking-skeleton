const fs = require('node:fs');
const path = require('node:path');
const file = path.resolve(__dirname, '../src/main/resources/templates/fragments/app-layout.html');
const html = fs.readFileSync(file, 'utf8');
const old = 'th:href="@{/operator/dashboard#profile}" title="Il mio profilo"';
const replacement = 'th:href="@{/operator/profile}" th:classappend="${activePage == \'profile\'} ? \'active\' : \'\'" th:attr="aria-current=${activePage == \'profile\'} ? \'page\' : null" title="Il mio profilo"';
if (html.includes(replacement)) { console.log('Profilo gia collegato.'); process.exit(0); }
if (html.split(old).length !== 2) throw new Error('Link profilo non univoco: nessuna modifica.');
fs.writeFileSync(file, html.replace(old, replacement), 'utf8');
console.log('OK: collegamento profilo aggiornato, icone V17 preservate.');
