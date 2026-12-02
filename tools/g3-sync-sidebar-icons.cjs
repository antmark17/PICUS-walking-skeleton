/* Sincronizza solo le icone SVG del layout MVC con lucide-react del prototipo. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { createRequire } = require('node:module');
const { pathToFileURL } = require('node:url');

const repo = path.resolve(__dirname, '..');
const prototype = path.resolve(process.argv[2] || path.join(repo, '..'));
const target = path.join(repo, 'src/main/resources/templates/fragments/app-layout.html');
const svgPattern = /<svg\b[^>]*>[\s\S]*?<\/svg>/g;
const menus = {
  'Dashboard': ['LayoutDashboard', 1],
  'Le mie richieste': ['ClipboardList', 1],
  'Richieste ricevute': ['ClipboardList', 1],
  'Proposte ricevute': ['Inbox', 2],
  'Appuntamenti': ['CalendarDays', 3],
  'Catalogo': ['BookOpen', 2],
  'Sezione 1 OPT': ['ListChecks', 1],
  'Statistiche OPT': ['ListChecks', 1],
  'Anagrafiche': ['Building2', 1],
  'Rendicontazione': ['FileText', 1],
  'Le mie schede': ['FileText', 1],
  'Il mio profilo': ['UserRound', 1]
};

function replaceIcon(block, svg) {
  const matches = block.match(svgPattern) || [];
  if (matches.length !== 1) throw new Error('Attesa esattamente una icona nel componente: ' + block.slice(0, 100));
  return block.replace(svgPattern, () => svg);
}
function replaceOnce(html, pattern, svg, label) {
  let count = 0;
  const next = html.replace(pattern, block => { count++; return replaceIcon(block, svg); });
  if (count !== 1) throw new Error('Componente non univoco: ' + label + ' (' + count + ')');
  return next;
}
async function main() {
  if (!fs.existsSync(target)) throw new Error('Layout Thymeleaf non trovato: ' + target);
  const pkg = path.join(prototype, 'package.json');
  if (!fs.existsSync(pkg)) throw new Error('Prototipo React non trovato: ' + pkg);
  const fromPrototype = createRequire(pkg);
  const React = fromPrototype('react');
  const { renderToStaticMarkup } = fromPrototype('react-dom/server');
  let lucide;
  try { lucide = fromPrototype('lucide-react'); }
  catch (err) {
    if (err.code !== 'ERR_REQUIRE_ESM') throw err;
    lucide = await import(pathToFileURL(fromPrototype.resolve('lucide-react')).href);
  }
  const render = (name, size = 16) => {
    const Icon = lucide[name] || lucide[name + 'Icon'] || lucide.default?.[name];
    if (!Icon) throw new Error('Icona non disponibile nella versione Lucide locale: ' + name);
    const svg = renderToStaticMarkup(React.createElement(Icon, {size, strokeWidth: 2, 'aria-hidden': true, focusable: 'false'}));
    if (!/^<svg\b[\s\S]*<\/svg>$/.test(svg)) throw new Error('SVG non valido: ' + name);
    return svg;
  };
  const original = fs.readFileSync(target, 'utf8');
  const counts = {};
  let html = original.replace(/<a\b[^>]*class="nav-item"[^>]*>[\s\S]*?<\/a>/g, block => {
    const opening = block.slice(0, block.indexOf('>') + 1);
    const title = opening.match(/\btitle="([^"]+)"/)?.[1];
    if (!Object.hasOwn(menus, title)) throw new Error('Voce del menu non riconosciuta: ' + title);
    counts[title] = (counts[title] || 0) + 1;
    return replaceIcon(block, render(menus[title][0]));
  });
  for (const [title, [, count]] of Object.entries(menus)) {
    if (counts[title] !== count) throw new Error('Numero di voci inatteso per ' + title + ': ' + (counts[title] || 0));
  }
  html = replaceOnce(html, /<a\b[^>]*class="sidebar-brand"[^>]*>[\s\S]*?<\/a>/g, render('HandHeart', 20), 'Marchio PICUS');
  html = replaceOnce(html, /<div\b[^>]*class="sidebar-account"[^>]*>[\s\S]*?<\/div>/g, render('UserRound'), 'Account');
  html = replaceOnce(html, /<button\b[^>]*class="nav-item logout-button"[^>]*>[\s\S]*?<\/button>/g, render('LogOut'), 'Esci');
  for (const id of ['openMenu', 'collapseMenu']) {
    html = replaceOnce(html, new RegExp('<button\\b[^>]*id="' + id + '"[^>]*>[\\s\\S]*?<\\/button>', 'g'), render('PanelLeft'), id);
  }
  // Invariante: nessun carattere fuori dai tag SVG deve cambiare.
  if (original.replace(svgPattern, '') !== html.replace(svgPattern, '')) throw new Error('Modifica fuori dalle icone: operazione annullata.');
  if (original === html) { console.log('Icone gia sincronizzate.'); return; }
  fs.writeFileSync(target, html, 'utf8');
  console.log('OK: 16 voci di menu, marchio, account, logout e 2 controlli sidebar sincronizzati.');
  console.log('Aggiornato solo: ' + path.relative(repo, target));
}
main().catch(err => { console.error('ERRORE: ' + err.message); console.error('Controlla il percorso del prototipo e le sue dipendenze.'); process.exitCode = 1; });
